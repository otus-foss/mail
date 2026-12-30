"""The date model: a small encoder over word pieces that says what each marked day is for, how it
is built from the base model, and how a trained one is kept in a file."""

import json

import sentencepiece as spm
import torch
import torch.nn.functional as F
from pieces import BASE_ID_SHIFT, DAY_ID, END, FIRST_PIECE, OTHER_ID, START, UNKNOWN, Pieces
from safetensors.torch import load_file
from torch import nn

KINDS = ["None", "Due", "Event", "Renewal", "TrialEnd"]
MAX_LENGTH = 512
DROPOUT = 0.1
# BERT's value, not PyTorch's default.
NORM_EPSILON = 1e-12
# The short names inside a checkpoint file. Files already trained use them, so new ones do too.
SAVED_NAMES = {
    "words": "e",
    "positions": "p",
    "norm": "n",
    "layers": "l",
    "classify": "c",
    "attention": "a",
    "query": "q",
    "key": "k",
    "value": "v",
    "output": "o",
    "attention_norm": "n1",
    "expand": "i",
    "reduce": "o",
    "output_norm": "n2",
}


class Attention(nn.Module):
    def __init__(self, width: int, heads: int):
        super().__init__()
        self.heads = heads
        self.query = nn.Linear(width, width)
        self.key = nn.Linear(width, width)
        self.value = nn.Linear(width, width)
        self.output = nn.Linear(width, width)

    def forward(self, x, mask):
        B, T, D = x.shape

        def by_head(y):
            return y.view(B, T, self.heads, D // self.heads).transpose(1, 2)

        attended = F.scaled_dot_product_attention(
            by_head(self.query(x)),
            by_head(self.key(x)),
            by_head(self.value(x)),
            attn_mask=mask,
            dropout_p=DROPOUT if self.training else 0.0,
        )
        return self.output(attended.transpose(1, 2).reshape(B, T, D))


class Layer(nn.Module):
    def __init__(self, width: int, heads: int, hidden: int):
        super().__init__()
        self.attention = Attention(width, heads)
        self.attention_norm = nn.LayerNorm(width, eps=NORM_EPSILON)
        self.expand = nn.Linear(width, hidden)
        self.reduce = nn.Linear(hidden, width)
        self.output_norm = nn.LayerNorm(width, eps=NORM_EPSILON)
        self.dropout = nn.Dropout(DROPOUT)

    def forward(self, x, mask):
        x = self.attention_norm(x + self.dropout(self.attention(x, mask)))
        return self.output_norm(x + self.dropout(self.reduce(F.gelu(self.expand(x)))))


class Model(nn.Module):
    def __init__(self, vocabulary: int, width: int, heads: int, hidden: int, depth: int):
        super().__init__()
        self.words = nn.Embedding(vocabulary, width)
        self.positions = nn.Embedding(MAX_LENGTH, width)
        self.norm = nn.LayerNorm(width, eps=NORM_EPSILON)
        self.layers = nn.ModuleList(Layer(width, heads, hidden) for _ in range(depth))
        self.classify = nn.Linear(width, len(KINDS))
        self.dropout = nn.Dropout(DROPOUT)
        self.dims = (vocabulary, width, heads, hidden, depth)

    def forward(self, ids, mask):
        embedded = self.words(ids) + self.positions.weight[: ids.shape[1]]
        x = self.dropout(self.norm(embedded))
        attend = mask[:, None, None, :]
        for layer in self.layers:
            x = layer(x, attend)
        return self.classify(x)


def from_base(base: str, layers: list[int], base_ids: list[int]) -> Model:
    """A model with the base model's weights for the chosen pieces and layers."""
    weights = {
        name.removeprefix("bert."): tensor
        for name, tensor in load_file(f"{base}/model.safetensors").items()
    }
    with open(f"{base}/config.json", encoding="utf-8") as file:
        config = json.load(file)
    model = Model(
        len(base_ids) + FIRST_PIECE,
        config["hidden_size"],
        config["num_attention_heads"],
        config["intermediate_size"],
        len(layers),
    )
    words = weights["embeddings.word_embeddings.weight"]
    tokenizer = spm.SentencePieceProcessor(model_file=f"{base}/sentencepiece.bpe.model")

    def average(samples):
        ids = [number + BASE_ID_SHIFT for text in samples for number in tokenizer.encode(text)]
        return words[ids].mean(0)

    def copy(target, name):
        target.weight[:] = weights[f"{name}.weight"]
        target.bias[:] = weights[f"{name}.bias"]

    with torch.no_grad():
        model.words.weight[FIRST_PIECE:] = words[base_ids]
        model.words.weight[START] = words[0]
        model.words.weight[END] = words[2]
        model.words.weight[UNKNOWN] = words[3]
        # The base model has no token for a marked day. Each mark starts as the average of what
        # it stands for: written dates for a day to judge, years and date words for any other.
        model.words.weight[DAY_ID] = average(["15 March", "12. Juni", "le 20 mai", "3 luglio"])
        model.words.weight[OTHER_ID] = average(["2027", "date", "Datum", "data"])
        # This model has no token types, so the vector of the only one is part of each position.
        model.positions.weight[:] = (
            weights["embeddings.position_embeddings.weight"][:MAX_LENGTH]
            + weights["embeddings.token_type_embeddings.weight"][0]
        )
        copy(model.norm, "embeddings.LayerNorm")
        for layer, number in zip(model.layers, layers, strict=True):
            for target, name in (
                (layer.attention.query, "attention.self.query"),
                (layer.attention.key, "attention.self.key"),
                (layer.attention.value, "attention.self.value"),
                (layer.attention.output, "attention.output.dense"),
                (layer.attention_norm, "attention.output.LayerNorm"),
                (layer.expand, "intermediate.dense"),
                (layer.reduce, "output.dense"),
                (layer.output_norm, "output.LayerNorm"),
            ):
                copy(target, f"encoder.layer.{number}.{name}")
        nn.init.normal_(model.classify.weight, std=0.02)
        nn.init.zeros_(model.classify.bias)
    return model


def saved_name(name: str) -> str:
    return ".".join(SAVED_NAMES.get(part, part) for part in name.split("."))


def save_checkpoint(path: str, model: Model, pieces: Pieces) -> None:
    torch.save(
        {
            "sd": {saved_name(name): tensor for name, tensor in model.state_dict().items()},
            "dims": model.dims,
            "pieces": pieces.pieces,
            "scores": pieces.scores,
        },
        path,
    )


def load_checkpoint(path: str) -> tuple[Model, Pieces]:
    saved = torch.load(path)
    model = Model(*saved["dims"])
    model.load_state_dict({name: saved["sd"][saved_name(name)] for name in model.state_dict()})
    return model, Pieces(saved["pieces"], saved["scores"])
