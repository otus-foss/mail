"""Compares the app's answers with PyTorch's, day by day.

check.py <checkpoint> <model.bin> <mails.jsonl> <mails.judged>

The last file holds the app's answers: a line for each passage, with "Kind:sureness" or "None" for
each mark. With BYTES=1, PyTorch rounds to one byte as the app does, so what is left is a
mistake.
"""

import os
import struct
import sys

import numpy as np
import torch
from mails import load
from network import KINDS, Model, load_checkpoint
from score import predict
from torch import nn


def as_bytes(values: torch.Tensor, smallest: float) -> torch.Tensor:
    """Rounded to one signed byte a number, with a scale for each row."""
    scale = values.abs().amax(-1, keepdim=True).clamp_min(smallest) / 127
    return torch.round(values / scale) * scale


def round_like_app(model: Model) -> None:
    """Rounds every table, and what goes into every linear layer."""
    for module in model.modules():
        if isinstance(module, (nn.Linear, nn.Embedding)):
            module.weight.data = as_bytes(module.weight.data, 1e-9)
        if isinstance(module, nn.Linear):
            module.register_forward_pre_hook(lambda _, inputs: (as_bytes(inputs[0], 1e-20),))


def sureness_asked(path: str) -> float:
    with open(path, "rb") as file:
        return struct.unpack("<iif", file.read(12))[2]


def main() -> None:
    checkpoint, exported, mails_path, judged_path = sys.argv[1:5]
    asked = sureness_asked(exported)
    torch.set_num_threads(8)
    model, pieces = load_checkpoint(checkpoint)
    if os.environ.get("BYTES"):
        round_like_app(model)
    # The app answers passage by passage, so each passage is judged as a mail of its own.
    passages = [dict(mail, passages=[p]) for mail in load(mails_path) for p in mail["passages"]]
    days = same = 0
    gaps = []
    judged = predict(model, pieces, passages)
    with open(judged_path, encoding="utf-8") as lines:
        for passage, chances, line in zip(passages, judged, lines, strict=True):
            answers = line.split()
            for day, (_, chance) in zip(passage["passages"][0]["days"], chances, strict=True):
                kind, colon, sureness = answers[day["mark"]].partition(":")
                days += 1
                sure = chance is not None and max(chance) >= asked
                best = KINDS[int(np.argmax(chance))] if sure else "None"
                same += best == kind
                if colon:
                    gaps.append(abs(float(sureness) - chance[KINDS.index(kind)]))
    gap = f"| gap in sureness: mean {np.mean(gaps):.4f} most {max(gaps):.4f}" if gaps else "no gaps"
    print(days, "days, same answer", same, gap)


if __name__ == "__main__":
    main()
