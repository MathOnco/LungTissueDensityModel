"""Shared typography and highlight colors for publication figures.

Use these values in plotting scripts so panels remain consistent across figures.
"""
FONT_SIZE = 10
PANEL_LABEL_SIZE = 14
BLUE_HIGHLIGHT = "#00a8e8"
GREEN_HIGHLIGHT = "#00a651"


# Use the standard URW Nimbus Sans OpenType font, compatible with Helvetica.
def helvetica_path():
    from pathlib import Path
    import os
    from matplotlib import font_manager
    override = os.environ.get("LUNG_HELVETICA_FONT")
    if override:
        path = Path(override)
    else:
        path = Path(font_manager.findfont(
            font_manager.FontProperties(family=["Nimbus Sans"], weight="normal"),
            fallback_to_default=False))
    if not path.is_file():
        raise FileNotFoundError(path)
    family = font_manager.FontProperties(fname=str(path)).get_name()
    if family != "Nimbus Sans":
        raise ValueError(f"Expected Nimbus Sans, got {family}: {path}")
    return str(path)


def use_helvetica():
    import matplotlib as mpl
    from matplotlib import font_manager
    path = helvetica_path()
    font_manager.fontManager.addfont(path)
    family = font_manager.FontProperties(fname=path).get_name()
    mpl.rcParams.update({"font.family": [family], "font.sans-serif": [family],
                         "mathtext.fontset": "custom", "mathtext.rm": family,
                         "mathtext.it": family, "mathtext.bf": family})
    if font_manager.findfont(font_manager.FontProperties(family=[family]), fallback_to_default=False) != path:
        raise RuntimeError("Matplotlib did not select Nimbus Sans")


def helvetica_pillow(size):
    from PIL import ImageFont
    return ImageFont.truetype(helvetica_path(), size)
