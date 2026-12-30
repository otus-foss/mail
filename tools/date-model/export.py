"""Writes a trained model as the app reads it: whole numbers and fractions little-endian, tables
as one byte per number.

export.py <checkpoint> <model.bin> <sureness the app asks for, such as 0.8>
"""

import hashlib
import struct
import sys
from typing import Self

import numpy as np
import torch
from network import Model, load_checkpoint
from pieces import Pieces
from torch import nn

# "OTDM" as the file's first four bytes.
MAGIC = 0x4D44544F
FORMAT = 1


def array(tensor: torch.Tensor) -> np.ndarray:
    return tensor.detach().numpy()


class Writer:
    def __init__(self):
        self.data = bytearray()

    def raw(self, data: bytes) -> Self:
        self.data.extend(data)
        return self

    def floats(self, values) -> Self:
        return self.raw(np.asarray(values, dtype="<f4").tobytes())

    def table(self, weights: torch.Tensor) -> Self:
        """A scale for each row, then the rows as signed bytes."""
        values = array(weights)
        scale = np.maximum(np.abs(values).max(1), 1e-9) / 127
        whole = np.clip(np.rint(values / scale[:, None]), -127, 127).astype(np.int8)
        return self.floats(scale).raw(whole.tobytes())

    def linear(self, layer: nn.Linear) -> Self:
        return self.table(layer.weight).floats(array(layer.bias))

    def norm(self, layer: nn.LayerNorm) -> Self:
        return self.floats(array(layer.weight)).floats(array(layer.bias))


def encode(model: Model, pieces: Pieces, sure: float) -> bytearray:
    _, width, heads, hidden, depth = model.dims
    positions = model.positions.num_embeddings
    sizes = (len(pieces.pieces), width, heads, hidden, depth, positions)
    out = Writer().raw(struct.pack("<iif", MAGIC, FORMAT, sure)).raw(struct.pack("<6i", *sizes))
    for piece, score in zip(pieces.pieces, pieces.scores, strict=True):
        text = piece.encode()
        out.floats([score]).raw(bytes([len(text)])).raw(text)
    out.table(model.words.weight).table(model.positions.weight).norm(model.norm)
    for layer in model.layers:
        attention = layer.attention
        out.linear(attention.query).linear(attention.key).linear(attention.value)
        out.linear(attention.output).norm(layer.attention_norm)
        out.linear(layer.expand).linear(layer.reduce).norm(layer.output_norm)
    return out.linear(model.classify).data


def main() -> None:
    checkpoint, path, sure = sys.argv[1:4]
    data = encode(*load_checkpoint(checkpoint), float(sure))
    with open(path, "wb") as file:
        file.write(data)
    print(len(data), hashlib.sha256(data).hexdigest())


if __name__ == "__main__":
    main()
