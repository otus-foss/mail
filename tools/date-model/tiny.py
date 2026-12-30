"""Writes the tiny model of the app's tests: made-up weights, and what PyTorch answers with them.

Paste the lines it prints into TinyModel.kt, and the answers into DateModelTest.kt.
"""

import base64
import textwrap

import torch
from check import round_like_app
from export import encode
from network import KINDS, Model
from pieces import FIRST_PIECE, Pieces
from torch import nn

PIECES = {
    "\u2581": -3.0,
    "\u2581we": -4.0,
    "\u2581meet": -5.0,
    "\u2581on": -3.5,
    "\u2581pay": -5.5,
    "\u2581by": -4.5,
    "\u2581part": -7.0,
    "part": -5.2,
    "y": -4.8,
    "e": -2.0,
    "t": -2.2,
    "ü": -8.0,
    ".": -1.5,
}
TEXTS = (
    "We meet on \ue000.",
    "we meet on \ue000.",
    "please pay by \ue000",
    "party on \ue000, not \ue001 \ue000",
    "\ue000 🎉 party  ü",
)
WIDTH, HEADS, HIDDEN, DEPTH, LENGTH = 4, 2, 8, 2, 16
SURE = 0.5
# Its answers differ in kind, and some are below SURE.
SEED = 20
KOTLIN_LINE = 104


def made_up() -> Model:
    model = Model(len(PIECES) + FIRST_PIECE, WIDTH, HEADS, HIDDEN, DEPTH)
    model.positions = nn.Embedding(LENGTH, WIDTH)
    torch.manual_seed(SEED)
    with torch.no_grad():
        for name, weights in model.named_parameters():
            if "norm" not in name:
                weights.normal_(std=0.9 if weights.dim() > 1 else 0.3)
    return model.eval()


@torch.no_grad()
def main() -> None:
    model = made_up()
    pieces = Pieces(list(PIECES), list(PIECES.values()))
    file = base64.b64encode(encode(model, pieces, SURE)).decode()
    print("\n".join(textwrap.wrap(file, KOTLIN_LINE)))
    round_like_app(model)
    for text in TEXTS:
        ids, days = pieces.encode(text)
        logits = model(torch.tensor([ids]), torch.ones(1, len(ids), dtype=torch.bool))[0, days]
        best = torch.softmax(logits, -1).max(-1)
        answers = zip(best.indices.tolist(), best.values.tolist(), strict=True)
        print(ascii(text), [(KINDS[kind], round(sureness, 4)) for kind, sureness in answers])


if __name__ == "__main__":
    main()
