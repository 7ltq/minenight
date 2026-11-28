# MineNight Headless Tab (experimental, Minecraft 1.21.11)

This optional client resource pack preserves the native 80-slot player list and skips GUI quads that sample the standard face/hat regions of 64x64 textures. It does not change player profiles, world skins or authentication. It can also affect other GUI face icons and any matching GUI texture region; this is not a tab-specific render hook. Test on a local client first. Do not require it on the server until tested. Higher-resolution skins and other versions are not supported. A conflicting core shader pack may override it or be overridden. Disable the pack if graphical artifacts appear.

Build ZIP: run `python3 tools/build_headless_tab_pack.py` from the repository root. Install the output in the client's resourcepacks folder and enable it. The server's tab module must use the native slots.
