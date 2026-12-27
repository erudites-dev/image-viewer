# Image Viewer

## 1. Place Images

Drop image files (`.png`, `.jpg`, `.jpeg`) into the `images/` directory next to this file.

- Files placed directly in `images/` form the **Main** category.
- Each subdirectory in `images/` becomes its own category, and subdirectories can be nested.
- Files are shown in numerical order (the number extracted from the filename).

```
images/
├── 1.png          ← Main
├── 2.png
└── rules/         ← "rules" category
    ├── 1.png
    ├── 2.png
    └── pvp/       ← "pvp" category inside "rules"
        └── 1.png
```

### Folder name and order

Put an optional `folder.json` (UTF-8) into any folder to change how it is shown:

```json
{
  "name": "Server Rules",
  "order": 10
}
```

- `name` — displayed name. Default: the folder's own name. In `images/` itself it renames **Main**.
- `order` — position among the folders next to it, lowest first. Default `0`, negative values allowed. Equal values are sorted by folder name.

Images are sent to players over the game connection at their original resolution. No extra port or firewall rule is needed.

## 2. Configure `config.json`

- `maxImageBytes` — largest image file offered to clients. Default `33554432` (32 MiB). Larger files are skipped.
- `maxUploadBytesPerSecond` — optional upload speed limit per player. Default `0` (unlimited, as fast as the connection allows).
- `keepAspectRatio` — `false` (default) stretches images to fill the screen, `true` fits them while keeping their aspect ratio.

Run `/imageviewer reload` after editing `config.json`, a `folder.json` or the images.

## Commands

- `/imageviewer reload` — reloads `config.json`, re-scans `images/` and pushes the updated list to every online player. Op level 2 (gamemaster) required.

---

Players press the **I** key (configurable client-side) in-game to open the viewer.
