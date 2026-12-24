"""The exported mails: reading them, turning them into rows to learn from, putting noise on their
text and batching them."""

import json
import os
import random
from collections.abc import Iterator
from typing import NamedTuple

import torch
from network import KINDS, MAX_LENGTH
from pieces import DAY_MARK, END, Pieces

VALID_MAILS = "../data/valid.jsonl"
# An older mail's header names only the dates the mail is about. A day it leaves out is less
# surely "None" than one that a tagged mail leaves untagged.
OLD_NONE_SHARE = 0.4


class Wanted(NamedTuple):
    kind: str
    day: str
    optional: bool


class Row(NamedTuple):
    """One passage: its text, and for each of its days which mark in the text it is, its kind and
    its weight. The text can also hold the marks of days that belong to another passage."""

    text: str
    marks: list[int]
    kinds: list[int]
    weights: list[float]


class Encoded(NamedTuple):
    ids: list[int]
    positions: list[int]
    kinds: list[int]
    weights: list[float]
    row: int


class Batch(NamedTuple):
    """Passages padded to one length. `rows`, `positions`, `kinds`, `weights` and `owners` have
    one entry for each day; an owner is (number of the row, number of the day in it)."""

    ids: torch.Tensor
    mask: torch.Tensor
    rows: torch.Tensor
    positions: torch.Tensor
    kinds: torch.Tensor
    weights: torch.Tensor
    owners: list[tuple[int, int]]


def wanted(want: str) -> list[Wanted]:
    """Reads "Kind date [time]; ~Kind date", where "~" marks a date that may also be missed."""
    if want == "NONE":
        return []
    return [
        Wanted(*entry.lstrip("~").split()[:2], entry.startswith("~")) for entry in want.split("; ")
    ]


def load(paths: str) -> list[dict]:
    """The mails of comma-separated JSON-lines files, each with its file's name as "src"."""
    mails = []
    for path in filter(None, paths.split(",")):
        with open(path, encoding="utf-8") as lines:
            mails += [dict(json.loads(line), src=os.path.basename(path)) for line in lines]
    return mails


def rows(mails: list[dict], old_weight: float) -> list[Row]:
    result = []
    for mail in mails:
        kind_of = {}
        for entry in wanted(mail["want"]):
            kind_of.setdefault(entry.day, entry.kind)
        old = mail["src"].startswith("old")
        weight = old_weight if old else 1.0
        for passage in mail["passages"]:
            kinds = [kind_of.get(day["day"], "None") for day in passage["days"]]
            weights = [
                weight * (OLD_NONE_SHARE if old and kind_of and kind == "None" else 1)
                for kind in kinds
            ]
            marks = [day["mark"] for day in passage["days"]]
            indexes = [KINDS.index(kind) for kind in kinds]
            result.append(Row(passage["text"], marks, indexes, weights))
    return result


def without_first_line(text: str) -> str:
    """Drops a short first line, the subject, if no day to judge goes with it."""
    first, _, rest = text.partition("\n")
    if "\n" in text[:120] and DAY_MARK in rest and DAY_MARK not in first:
        return rest
    return text


def with_typos(text: str) -> str:
    """About one letter in 60 dropped, doubled or made small."""
    letters = list(text)
    for _ in range(max(1, len(letters) // 60)):
        at = random.randrange(len(letters))
        if letters[at].isalpha():
            letters[at] = random.choice(["", letters[at] * 2, letters[at].lower()])
    return "".join(letters)


def noisy(text: str) -> str:
    """The text as a less careful sender might have written it."""
    if random.random() < 0.12:
        text = text.lower()
    if random.random() < 0.15:
        text = without_first_line(text)
    if random.random() < 0.25:
        text = with_typos(text)
    return text


def collate(group: list[Encoded]) -> Batch:
    longest = max(len(item.ids) for item in group)
    ids = torch.full((len(group), longest), END, dtype=torch.long)
    mask = torch.zeros(len(group), longest, dtype=torch.bool)
    for number, item in enumerate(group):
        ids[number, : len(item.ids)] = torch.tensor(item.ids)
        mask[number, : len(item.ids)] = True
    return Batch(
        ids,
        mask,
        torch.tensor([number for number, item in enumerate(group) for _ in item.positions]),
        torch.tensor([position for item in group for position in item.positions]),
        torch.tensor([kind for item in group for kind in item.kinds]),
        torch.tensor([weight for item in group for weight in item.weights], dtype=torch.float),
        [(item.row, day) for item in group for day in range(len(item.positions))],
    )


def batches(rows: list[Row], pieces: Pieces, size: int, train: bool) -> Iterator[Batch]:
    """Batches of passages of like length. For training, with noise and in a random order."""
    encoded = []
    for number, row in enumerate(rows):
        ids, positions = pieces.encode(noisy(row.text) if train else row.text)
        # A longer text gets no answers from the app either.
        if len(ids) <= MAX_LENGTH:
            days = [positions[mark] for mark in row.marks]
            encoded.append(Encoded(ids, days, row.kinds, row.weights, number))

    def length(item):
        return len(item.ids)

    if train:
        random.shuffle(encoded)
        # Sorted by length only within 20 batches' worth: little padding, and a new mix each time.
        pool = size * 20
        pools = [sorted(encoded[i : i + pool], key=length) for i in range(0, len(encoded), pool)]
    else:
        pools = [sorted(encoded, key=length)]
    groups = [pool[i : i + size] for pool in pools for i in range(0, len(pool), size)]
    if train:
        random.shuffle(groups)
    for group in groups:
        yield collate(group)
