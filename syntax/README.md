This directory contains syntax xml files for type checking.

Populated by `tools/generate_command_data.py` from two sources:

* [arma-commands-syntax](https://github.com/kayler-renslow/arma-commands-syntax)
  (2020 upstream definitions, `<command>.xml` per SQF command)
* The current Arma 3 wiki command data (typed signatures), scraped into
  `data/wiki_index.json` by the
  [Arma-3-SQF-Linter project](https://github.com/Mallen-git/Arma-3-SQF-Linter).
  Commands added to Arma 3 after 2020 (e.g. HashMap commands from 2.14) are
  generated from those typed signatures.

Operator definitions live in `operators/` and are maintained by hand.

Regenerate with:

```
python tools/generate_command_data.py
```

Requires network access (clones the upstream repo and downloads the wiki
index). The generated files are committed to the repo.
