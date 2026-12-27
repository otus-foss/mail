"""Trains the date model on the exported mails, then scores it."""

import argparse
import math
import os
import random
import re
import subprocess
import sys
import time
from collections import Counter

import torch
import torch.distributed as dist
import torch.nn.functional as F
from mails import VALID_MAILS, Batch, Row, batches, load, rows
from network import KINDS, Model, from_base, save_checkpoint
from pieces import Pieces, pick
from score import VALID_NAME, predict, show
from torch import nn

# For the scoring at the end, when the other processes have finished.
SCORING_THREADS = 16


def arguments() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    add = parser.add_argument
    add("--base", default="../base/multilingual-e5-small")
    add("--layers", default="0,1,2,3,4,5,6,7,8,9,10,11", help="layers of the base model to keep")
    add("--vocab", type=int, default=16000, help="number of word pieces")
    add("--epochs", type=float, default=4)
    add("--lr", type=float, default=1e-4)
    add("--bs", type=int, default=32, help="passages in a batch, over all processes")
    add("--seed", type=int, default=1)
    add("--threads", type=int, default=4, help="threads of each process")
    add("--procs", type=int, default=6, help="processes that share each batch")
    add("--port", type=int, default=29511, help="local port the processes meet on")
    add("--train", default="../data/new.jsonl,../data/old.jsonl")
    add("--valid", default=VALID_MAILS)
    add("--out", required=True, help="checkpoint to write")
    add("--old-weight", type=float, default=0.5, help="weight of the mails from old*.jsonl")
    add("--hold", default="", help="regex of ids kept out of training and scored too")
    args = parser.parse_args()
    # A batch of only old mails would otherwise divide its loss by a weight of zero.
    if args.old_weight <= 0:
        parser.error("--old-weight must be above 0")
    return args


def say(rank: int, *values) -> None:
    if rank == 0:
        print(*values, flush=True)


def join_processes(procs: int, port: int, rank: int) -> list[subprocess.Popen]:
    """With more than one process, the first starts the others, and all join one group."""
    if procs <= 1:
        return []
    others = []
    if "RANK" not in os.environ:
        others = [
            subprocess.Popen([sys.executable, *sys.argv], env=dict(os.environ, RANK=str(number)))
            for number in range(1, procs)
        ]
    address = f"tcp://127.0.0.1:{port}"
    dist.init_process_group("gloo", init_method=address, rank=rank, world_size=procs)
    return others


def backward(model: Model, batch: Batch, rank: int, procs: int) -> torch.Tensor:
    """The loss and gradients of this process's share of a batch. Every process draws the same
    batches and takes every procs-th row of each."""
    taken = (batch.rows % procs) == rank
    # A short last batch can have fewer rows than there are processes.
    if not taken.any():
        return torch.zeros(())
    mine = torch.arange(rank, len(batch.ids), procs)
    logits = model(batch.ids[mine], batch.mask[mine])
    losses = F.cross_entropy(
        logits[batch.rows[taken] // procs, batch.positions[taken]],
        batch.kinds[taken],
        reduction="none",
        label_smoothing=0.05,
    )
    # Divided by the whole batch's weight, so that the shares add up to its mean.
    loss = (losses * batch.weights[taken]).sum() / batch.weights.sum()
    loss.backward()
    return loss


def add_up(model: Model, loss: torch.Tensor) -> torch.Tensor:
    """Sums the gradients and the loss over the processes, in one message."""
    gradients = [p.grad if p.grad is not None else torch.zeros_like(p) for p in model.parameters()]
    flat = torch.cat([g.reshape(-1) for g in gradients] + [loss.detach().reshape(1)])
    dist.all_reduce(flat)
    start = 0
    for parameter, gradient in zip(model.parameters(), gradients, strict=True):
        parameter.grad = flat[start : start + gradient.numel()].view_as(gradient).clone()
        start += gradient.numel()
    return flat[-1]


def fit(model: Model, data: list[Row], pieces: Pieces, args: argparse.Namespace, rank: int) -> None:
    # Weight decay on the tables only, not on biases and norms.
    optimizer = torch.optim.AdamW(
        [
            {"params": [p for p in model.parameters() if p.dim() > 1], "weight_decay": 0.01},
            {"params": [p for p in model.parameters() if p.dim() < 2], "weight_decay": 0},
        ],
        lr=args.lr,
    )
    steps = int(args.epochs * math.ceil(len(data) / args.bs))
    done = 0
    summed = 0
    started = time.time()
    while done < steps:
        before = done
        model.train()
        for batch in batches(data, pieces, args.bs, train=True):
            if done >= steps:
                break
            # Up over the first tenth of the steps, and down to zero over all of them.
            warm_up = min(1, (done + 1) / (0.1 * steps))
            decay = max(0, (steps - done) / steps)
            for group in optimizer.param_groups:
                group["lr"] = args.lr * warm_up * decay
            optimizer.zero_grad(set_to_none=False)
            loss = backward(model, batch, rank, args.procs)
            if args.procs > 1:
                loss = add_up(model, loss)
            nn.utils.clip_grad_norm_(model.parameters(), 1.0)
            optimizer.step()
            done += 1
            summed += loss.item()
            if done % 50 == 0:
                seconds = time.time() - started
                say(rank, f"step {done}/{steps} loss {summed / 50:.3f} {seconds:.0f}s")
                summed = 0
        if done == before:
            raise SystemExit("Nothing to train on: every passage is longer than the model reads.")


def main() -> None:
    args = arguments()
    rank = int(os.environ.get("RANK", "0"))
    torch.set_num_threads(args.threads)
    random.seed(args.seed)
    torch.manual_seed(args.seed)
    others = join_processes(args.procs, args.port, rank)

    def is_held(mail):
        return bool(args.hold) and re.search(args.hold, mail["id"]) is not None

    mails = load(args.train)
    valid = load(args.valid)
    held = [mail for mail in mails if is_held(mail)]
    mails = [mail for mail in mails if not is_held(mail)]
    data = rows(mails, args.old_weight)
    pieces, base_ids = pick(args.base, [row.text for row in data], args.vocab)
    model = from_base(args.base, [int(number) for number in args.layers.split(",")], base_ids)
    kinds = Counter(KINDS[kind] for row in data for kind in row.kinds)
    millions = sum(p.numel() for p in model.parameters()) / 1e6
    say(
        rank,
        len(mails),
        "mails",
        len(data),
        "passages",
        kinds,
        "held",
        len(held),
        "params",
        millions,
    )
    started = time.time()
    fit(model, data, pieces, args, rank)
    if rank:
        return
    for process in others:
        process.wait()
    torch.set_num_threads(SCORING_THREADS)
    os.makedirs(os.path.dirname(args.out) or ".", exist_ok=True)
    save_checkpoint(args.out, model, pieces)
    show(VALID_NAME, valid, predict(model, pieces, valid))
    if held:
        show("held out", held, predict(model, pieces, held))
    print(f"done {time.time() - started:.0f}s")


if __name__ == "__main__":
    main()
