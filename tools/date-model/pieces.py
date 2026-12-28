"""The word pieces of the four languages, chosen from the base model's vocabulary, and text split
into them as the app does it."""

import re
from collections import Counter

import sentencepiece as spm

DAY_MARK, OTHER_MARK = "\ue000", "\ue001"
# The model's first ids. The chosen pieces follow them.
START, END, UNKNOWN, DAY_ID, OTHER_ID = range(5)
FIRST_PIECE = 5
# The base model's weights have one more token in front than its SentencePiece file counts.
BASE_ID_SHIFT = 1
# Kept however rare they are, so that any text can be spelled out letter by letter.
ALWAYS_KEPT = set(
    "".join(map(chr, range(33, 127)))
    + "àâäáãåæçèéêëìíîïñòóôöõøœùúûüÿßÀÂÄÁÇÈÉÊËÌÍÎÏÒÓÔÖŒÙÚÛÜ"
    + "€£–—’‘“”„«»•·…°ºª§½¼¾×→✓\u2581"
)


class Pieces:
    """Unigram pieces: the split with the highest total score wins."""

    def __init__(self, pieces: list[str], scores: list[float]):
        self.pieces = pieces
        self.scores = scores
        self.score_of = dict(zip(pieces, scores, strict=True))
        self.id_of = {piece: number for number, piece in enumerate(pieces, FIRST_PIECE)}
        self.longest = max(map(len, pieces))
        self.unknown_score = min(scores) - 10

    def split(self, text: str) -> list[int]:
        # SentencePiece writes a space as U+2581, and puts one in front of the first word.
        marked = "\u2581" + re.sub(r"\s+", "\u2581", text.strip()) if text.strip() else ""
        length = len(marked)
        best = [0.0] + [-1e30] * length
        back = [0] * (length + 1)
        for start in range(length):
            so_far = best[start]
            single_known = False
            for end in range(start + 1, min(length, start + self.longest) + 1):
                score = self.score_of.get(marked[start:end])
                if score is None:
                    continue
                if end == start + 1:
                    single_known = True
                if so_far + score > best[end]:
                    best[end] = so_far + score
                    back[end] = start
            if not single_known and so_far + self.unknown_score > best[start + 1]:
                best[start + 1] = so_far + self.unknown_score
                back[start + 1] = start
        ids = []
        end = length
        while end > 0:
            ids.append(self.id_of.get(marked[back[end] : end], UNKNOWN))
            end = back[end]
        return ids[::-1]

    def encode(self, text: str) -> tuple[list[int], list[int]]:
        """The text's ids, and where among them the days to judge stand."""
        ids, day_positions = [START], []
        for part in re.split(f"([{DAY_MARK}{OTHER_MARK}])", text):
            if part == DAY_MARK:
                day_positions.append(len(ids))
                ids.append(DAY_ID)
            elif part == OTHER_MARK:
                ids.append(OTHER_ID)
            else:
                ids += self.split(part)
        return [*ids, END], day_positions


def pick(base: str, texts: list[str], size: int) -> tuple[Pieces, list[int]]:
    """The `size` most used pieces of the word lists and the texts, and their ids in the base
    model. The word lists (en.freq and so on) are read from the working folder."""
    tokenizer = spm.SentencePieceProcessor(model_file=f"{base}/sentencepiece.bpe.model")
    uses = Counter()
    for language in ("en", "de", "fr", "it"):
        with open(f"{language}.freq", encoding="utf-8") as lines:
            words = [line.split() for line in lines]
        total = sum(int(count) for _, count in words)
        for word, count in words:
            # The lists are in lower case. A capitalised word is rarer, but mail has it too.
            for form, share in ((word, 1.0), (word.capitalize(), 0.4)):
                for piece in tokenizer.encode(form, out_type=str):
                    # Per million words, so that one use in the mails (1.0) can compete.
                    uses[piece] += share * int(count) / total * 1e6
    for text in texts:
        unmarked = re.sub(f"[{DAY_MARK}{OTHER_MARK}]", " ", text)
        for piece in tokenizer.encode(unmarked, out_type=str):
            uses[piece] += 1.0
    known = {tokenizer.id_to_piece(number) for number in range(tokenizer.get_piece_size())}
    chosen = [char for char in ALWAYS_KEPT if char in known]
    if size < len(chosen):
        raise SystemExit(f"--vocab must be at least {len(chosen)}, the characters always kept")
    common = [p for p, _ in uses.most_common() if p in known and p not in ALWAYS_KEPT]
    chosen += common[: size - len(chosen)]
    chosen.sort(key=tokenizer.piece_to_id)
    numbers = [tokenizer.piece_to_id(piece) for piece in chosen]
    pieces = Pieces(chosen, [tokenizer.get_score(number) for number in numbers])
    return pieces, [number + BASE_ID_SHIFT for number in numbers]
