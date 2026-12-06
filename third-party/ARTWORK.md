# Character and weapon artwork

The 128 character portraits and 243 weapon icons in `app/src/main/assets/art/` are
unmodified thumbnails from the Paimon.moe repository, pinned to commit
`f6b24bb174ddf1ae3a2db0539b4daf992beec529` (24 November 2026).

- Original repository: https://github.com/MadeBaruna/paimon-moe
- Pinned character directory: https://github.com/MadeBaruna/paimon-moe/tree/f6b24bb174ddf1ae3a2db0539b4daf992beec529/static/images/characters
- Pinned weapon directory: https://github.com/MadeBaruna/paimon-moe/tree/f6b24bb174ddf1ae3a2db0539b4daf992beec529/static/images/weapons

**Genshin Impact content and artwork belong to HoYoverse.** Paimon.moe identifies
that ownership in its project attribution. Its MIT repository license does not
transfer ownership of HoYoverse's artwork or establish a separate grant for game
art. Wishkeep is an independent fan-made tool and claims no ownership of these
images or official affiliation. This attribution is not a representation of
HoYoverse approval or a general commercial redistribution license.

There are 369 PNG images and two WebP images. The source files for Alyosha and
Odette use `.png` filenames but contain WebP data. Their local filenames use
`.webp` so Android serves the correct media type; their original bytes and Git
blob hashes are unchanged.

`art-sources.json` retains every source URL, catalog ID/name, original byte size,
and Git blob SHA. `tools/fetch_art.py` downloads only the pinned paths and verifies
the original bytes before generating `art-data.js`. The app loads bundled local
images and makes no requests to the image host at runtime. No artwork has been
generated, altered, or relabeled as the work of another creator.
