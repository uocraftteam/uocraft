"""Lets mkdocs-static-i18n use Asturian.

The plugin only accepts two-letter language codes and Asturian has none: its code is "ast".
List "asturian" before "i18n" in mkdocs.yml, so this runs before the languages are validated.
"""
import re

from mkdocs.plugins import BasePlugin
from mkdocs_static_i18n import config, folder, suffix

_pattern = re.compile(f"{config.RE_LOCALE.pattern}|^ast$")
config.RE_LOCALE = folder.RE_LOCALE = suffix.RE_LOCALE = _pattern


class AsturianPlugin(BasePlugin):
    pass
