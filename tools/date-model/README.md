# Date model

These tools make the model that Otus Mail uses to say what a marked day in a mail is for: None, Due,
Event, Renewal or TrialEnd. [The date model](../../docs/date-model.md) says what the app does with it.

## Setup

Keep data and models outside the repository. Run the commands from `words/` in this layout, so the
default paths resolve. You need Python 3.12.

```text
work/
  base/multilingual-e5-small/   the base model
  data/                         new.txt, old.txt, valid.txt, and new.jsonl, old.jsonl, valid.jsonl
  words/                        en.freq, de.freq, fr.freq, it.freq
  out/                          trained models
```

```sh
TOOLS=/path/to/mail/tools/date-model
python3.12 -m venv ../venv && . ../venv/bin/activate
pip install -r "$TOOLS/requirements.txt"
```

The base model is `intfloat/multilingual-e5-small` from Hugging Face, under the [MIT
license](../../LICENSES/MIT-multilingual-e5-small.txt), which goes with every published model.

```sh
python -c 'from huggingface_hub import snapshot_download
snapshot_download("intfloat/multilingual-e5-small", local_dir="../base/multilingual-e5-small",
    allow_patterns=["config.json", "model.safetensors", "sentencepiece.bpe.model", "README.md"])'
```

## Word lists

Each `*.freq` file has 50,000 lines, a word and its count, most frequent first. Training uses them,
with the mails, to choose which word pieces of the base model to keep.

```sh
for language in en de fr it; do
  curl -o $language.freq "https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/$language/${language}_50k.txt"
done
```

The lists are under CC BY-SA 4.0. No part of them goes into the model or the app.

## Mails

The mails are made up. They come with each published model, as `date-model-<version>-mails.zip`:
`new.txt` and `old.txt` to learn from and `valid.txt` to measure with. No real mail belongs in them. A
file holds one mail after the other:

```text
=== en-a-001 | person friend | Event 2027-03-04
R: 2027-02-20
S: Thursday
Hi Mia, I've kept Thursday 4 March free for you. Just bring the old keys.
```

The first line has an id, who wrote and about what, and the dates the mail should give: `NONE`, or a
list such as `Due 2027-03-15; ~Event 2027-04-02 14:00`, where `~` marks a date that may be missed. `R:`
is the day it arrived and `S:` the subject. `F: list` is for a mailing list, and `Z:` names another
time zone than `Europe/Zurich`. HTML follows a line `~~~html`.

The app's own code finds and marks the days, so what the model learns from is what it gets later. Run
this in the root of the repository, with full paths. It writes a `.jsonl` file beside each `.txt`.

```sh
DATE_MAILS=/work/data/new.txt,/work/data/old.txt,/work/data/valid.txt \
  ./gradlew :shared:testAndroidHostTest --tests '*DateModelStepsTest.markMails' --rerun
```

Mails from a file whose name starts with `old` count less in training (`--old-weight`).

## Train

```sh
python "$TOOLS/train.py" --layers 0,2,5,8 --epochs 5 --lr 1.5e-4 \
  --hold 'c-0[0-5][0-9]$' --out ../out/model.pt
```

Training starts 6 processes of 4 threads each. Change that with `--procs` and `--threads`. Give a
second training on the same machine its own `--port`. `--hold REGEX` keeps the mails with a
matching id out of training and scores them separately. `--help` lists the other settings.
Training ends by scoring the model, and `score.py` scores it again.

```sh
python "$TOOLS/score.py" ../out/model.pt --valid ../data/valid.jsonl
```

## Export

The last number is how sure the model must be before the app takes its answer. Training keeps the model
from ever being more than about 97% sure, so a number near that finds hardly anything. The command
prints the file's size and SHA-256.

```sh
python "$TOOLS/export.py" ../out/model.pt ../out/model.bin 0.93
```

## Check

The app's engine has to answer as PyTorch does. The first command writes the app's answers to
`valid.judged`, the second compares them. With `BYTES=1`, PyTorch rounds its numbers to bytes as the
app does, so a remaining gap points to a mistake in one of the two.

```sh
DATE_MODEL=/work/out/model.bin DATE_MAILS=/work/data/valid.jsonl \
  ./gradlew :shared:testAndroidHostTest --tests '*DateModelStepsTest.judgePassages' --rerun
BYTES=1 python "$TOOLS/check.py" ../out/model.pt ../out/model.bin ../data/valid.jsonl ../data/valid.judged
```

The step `readMails` takes the same two variables with the `.txt` files. It writes a `.read` file with
the dates the app shows for each mail beside those it should show.

`tiny.py` makes the model of a kilobyte that the app's tests run.

## Publishing a model

Each model is a release of this repository, tagged `date-model-<version>`. The app downloads it from
there, so a published one never changes. A new one takes the next number.

1. Name the exported file `date-model-<version>.bin`, and zip `new.txt`, `old.txt` and `valid.txt` as
   `date-model-<version>-mails.zip`.
2. Publish both with the licence of the base model. `--prerelease` keeps the model from becoming the
   repository's "Latest" release. The [nightly job](../../docs/nightly.md) and the app's updater skip
   it.

   ```sh
   gh release create date-model-1 date-model-1.bin date-model-1-mails.zip \
     LICENSES/MIT-multilingual-e5-small.txt --prerelease --title "Date model 1" \
     --notes "The model behind Find more dates, made from multilingual-e5-small (MIT), and the made-up mail it learned from."
   ```
3. Put its version, address, size and SHA-256 in `PublishedModel.kt`, and its results below.

## Results

### Date model 1

Measured once, on 360 made-up mails that were written apart from the work on the model and kept
closed until it was done: 160 with a date to find and 200 without, a quarter in each language. The
app's own code read them, first with the finder alone and then with the model behind it. The model
has to pass point 8 of [decision
0026](https://github.com/otus-foss/core/blob/main/docs/decisions/0026-date-model.md).

| | Finder alone | With the model |
|---|---|---|
| Dates found | 82 of 160 (51 %) | 136 of 160 (85 %) |
| In mail from people | 38 of 112 (34 %) | 89 of 112 (79 %) |
| In mail from companies | 44 of 48 (92 %) | 47 of 48 (98 %) |
| Wrong date in a mail without one | 0 of 200 | 1 of 200 |

| Where the finder found nothing | Has to be | Is |
|---|---|---|
| Dates found | at least half | 54 of 77 (70 %) |
| Wrong date in a mail without one | under 4 in 100 | 1 of 200 (0.5 %) |

No date that was found fell on the wrong day, and one had the wrong time. English, German, French
and Italian each have 33 to 35 of 40.

Of the 24 dates still missed, 6 are appointments and visits at home, 6 are matches, rehearsals and
meetings of a group, 6 are people who ask for something back by a day, and 4 are arrivals and stays.
In mail longer than one part the model finds fewer: 60 of 114 where the finder found nothing, with 1
wrong date in 116 mails, on mails written for the training and held out from it.

These are made-up mails. How the model does on real ones is not measured.
