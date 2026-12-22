"""Sphinx configuration for LM Relay (LocalNode)."""

from __future__ import annotations

import re
from pathlib import Path

project = 'LM Relay'
author = 'Inspyre-Softworks'
copyright = '2026, Inspyre-Softworks, Taylor B.'

# The Android Gradle configuration is the source of truth for app releases.
gradle = (Path(__file__).resolve().parents[1] / 'app/build.gradle.kts').read_text(
    encoding='utf-8'
)
release = re.search(r'versionName\s*=\s*"([^"]+)"', gradle).group(1)
version = release

extensions = [
    'myst_parser',
    'sphinx.ext.autosectionlabel',
]
autosectionlabel_prefix_document = True
source_suffix = {'.rst': 'restructuredtext', '.md': 'markdown'}
root_doc = 'index'
exclude_patterns = ['_build', 'Thumbs.db', '.DS_Store']
html_theme = 'sphinx_rtd_theme'
html_theme_options = {'navigation_depth': 3}
html_title = f'{project} {release} documentation'
