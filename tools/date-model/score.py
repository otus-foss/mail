"""What a model says about the marked days of mails, and how often that is right.

score.py <checkpoint> [--valid mails.jsonl]
"""

import argparse
from collections import Counter
from collections.abc import Callable

import numpy as np
import torch
from mails import VALID_MAILS, Row, batches, load, wanted
from network import KINDS, Model, load_checkpoint
from pieces import Pieces

# What the validation mails are called in the printed lines.
VALID_NAME = "check10"
THRESHOLDS = (0.5, 0.7, 0.8, 0.9, 0.95)
GROUPS = (
    ("all", lambda mail: True),
    ("rules find nothing", lambda mail: not mail["rules"]),
    ("people, rules find nothing", lambda mail: not mail["rules"] and "person" in mail["kind"]),
)


@torch.no_grad()
def predict(model: Model, pieces: Pieces, mails: list[dict]) -> list[list[tuple]]:
    """For each mail, (day, chance of each kind) of every day to judge. A day in a text that is too
    long for the model has None for its chances."""
    model.eval()
    passages = [passage for mail in mails for passage in mail["passages"]]
    rows = [
        Row(p["text"], [d["mark"] for d in p["days"]], [0] * len(p["days"]), [1.0] * len(p["days"]))
        for p in passages
    ]
    chances = [[None] * len(p["days"]) for p in passages]
    for batch in batches(rows, pieces, 64, train=False):
        logits = model(batch.ids, batch.mask)[batch.rows, batch.positions]
        for (row, day), chance in zip(batch.owners, torch.softmax(logits, -1).numpy(), strict=True):
            chances[row][day] = chance
    answers = iter(chances)
    return [
        [
            (day["day"], chance)
            for passage in mail["passages"]
            for day, chance in zip(passage["days"], next(answers), strict=True)
        ]
        for mail in mails
    ]


def decide(judged: list[tuple], threshold: float) -> list[tuple[str, str]]:
    """The earliest day of each kind that the model is sure enough of, as (kind, day)."""
    earliest = {}
    for day, chance in judged:
        if chance is None:
            continue
        best = int(np.argmax(chance))
        kind = KINDS[best]
        if kind != "None" and chance[best] >= threshold:
            earliest[kind] = min(day, earliest.get(kind, day))
    return list(earliest.items())


def score(mails: list[dict], judged: list, threshold: float, only: Callable) -> Counter:
    """Over mails with a date: found (a date that must be found), any and bad (a right and a wrong
    one). Over mails without (none): wrong."""
    counts = Counter()
    for mail, days in zip(mails, judged, strict=True):
        if not only(mail):
            continue
        entries = wanted(mail["want"])
        got = decide(days, threshold)
        if not entries:
            counts["none"] += 1
            counts["wrong"] += bool(got)
            continue
        right = {(entry.kind, entry.day) for entry in entries}
        counts["dates"] += 1
        counts["found"] += any((e.kind, e.day) in got for e in entries if not e.optional)
        counts["any"] += any(answer in right for answer in got)
        counts["bad"] += any(answer not in right for answer in got)
    return counts


def summary(counts: Counter) -> str:
    return (
        f"found {counts['found']}/{counts['dates']} any {counts['any']} bad {counts['bad']}, "
        f"wrong {counts['wrong']}/{counts['none']}"
    )


def show(name: str, mails: list[dict], judged: list) -> None:
    for label, only in GROUPS:
        results = " | ".join(
            f"{threshold}: {summary(score(mails, judged, threshold, only))}"
            for threshold in THRESHOLDS
        )
        print(f"  {name} | {label}: {results}", flush=True)


def main() -> None:
    parser = argparse.ArgumentParser(description="Score a trained model.")
    parser.add_argument("checkpoint")
    parser.add_argument("--valid", default=VALID_MAILS)
    args = parser.parse_args()
    model, pieces = load_checkpoint(args.checkpoint)
    valid = load(args.valid)
    show(VALID_NAME, valid, predict(model, pieces, valid))


if __name__ == "__main__":
    main()
