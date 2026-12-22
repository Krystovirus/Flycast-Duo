# SPDX-License-Identifier: GPL-2.0-or-later
"""Run after the Duo integration on a clean, pinned Android tree."""
from pathlib import Path
import sys

root = Path(sys.argv[1] if len(sys.argv) > 1 else 'upstream')
changes = {}

def edit(name, old, new, n=1):
    path = root / name
    data = changes[path] if path in changes else path.read_text('utf-8')
    if data.count(old) != n:
        raise SystemExit(f'Unexpected source in {name} near {old!r}. No changes written.')
    changes[path] = data.replace(old, new)

app = 'shell/android-studio/flycast/'
edit(app+'build.gradle.kts', '"io.github.krystovirus.flycastduo"', '"io.github.krystovirus.flycastduo.wide"')
edit(app+'src/main/res/values/donottranslate.xml', '>Flycast Duo</string>', '>Flycast Duo Wide</string>')
edit('core/cfg/option.h', 'extern Option<bool> Widescreen;', '''extern Option<bool> DuoWide;
bool duoActive();
bool duoWidescreen();
bool duoSuper();
int duoStretch();
extern Option<bool> Widescreen;''')
old = 'Option<bool> Widescreen("rend.WideScreen");'
edit('core/cfg/option.cpp', old, 'Option<bool> DuoWide("rend.DuoWide", false);\n'+old)
matrix = 'core/rend/transform_matrix.cpp'
for file, n in [('input/mouse.cpp', 2), ('rend/transform_matrix.cpp', 2),
                ('rend/transform_matrix.h', 1), ('rend/gles/gldraw.cpp', 2),
                ('rend/vulkan/overlay.cpp', 3), ('rend/osd.cpp', 1)]:
    edit('core/'+file, 'config::ScreenStretching', 'config::duoStretch()', n)
edit(matrix, 'config::Widescreen', 'config::duoWidescreen()', 4)
edit(matrix, 'config::SuperWidescreen', 'config::duoSuper()', 3)
edit(matrix, 'if (config::IntegerScale)', 'if (config::IntegerScale && !config::duoActive())')
anchor = '#include <glm/gtx/transform.hpp>'
edit(matrix, anchor, anchor+'''

namespace config {
bool duoActive()
{
    const auto& d = ::settings.display;
    return DuoWide.get() && !Rotate90.get() && !EmulateFramebuffer.get()
        && !WidescreenGameHacks.get() && d.height > 0 && d.width >= d.height;
}

bool duoWidescreen()
{
    const auto& d = ::settings.display;
    return duoActive() ? d.width * 3 > d.height * 4 : Widescreen.get();
}

bool duoSuper()
{
    return duoActive() || SuperWidescreen.get();
}

int duoStretch()
{
    return duoActive() ? 100 : ScreenStretching.get();
}
} // namespace config''')

ui = 'core/ui/settings_video.cpp'
edit(ui, 'array<float, 13> scalings{', 'array<float, 14> scalings{')
edit(ui, 'array<std::string, 13> scalingsText{', 'array<std::string, 14> scalingsText{')
edit(ui, '2.f, 2.5f, 3.f', '2.f, 2.25f, 2.5f, 3.f')
edit(ui, '"x2", "x2.5", "x3"', '"x2", "x2.25", "x2.5", "x3"')
edit(ui, 'if (!config::Widescreen)', '''if (config::duoActive() && config::duoWidescreen())
                resLabels[i] = std::to_string((int)std::round(vres[i] * (float)settings.display.width / settings.display.height / 2.f) * 2) + "x" + std::to_string(vres[i]);
            else if (!config::duoWidescreen())''')
edit(ui, '#include "settings.h"', '#include <cmath>\n#include "settings.h"')

title = 'Duo Wide'
desc = 'Expand the view to the game window without horizontal stretching. Disable rotation, full framebuffer emulation and widescreen cheats first. Objects may pop in at the edges.'
warn = 'Duo Wide is inactive with these settings.'
marker = '    header(T("Aspect Ratio"));\n    {'
edit(ui, marker, marker+f'''
        {{
            DisabledScope lock(game_started);
            OptionCheckbox(T("{title}"), config::DuoWide, T("{desc}"));
        }}
        if (config::DuoWide && !config::duoActive())
            ImGui::TextWrapped("%s", T("{warn}"));''')
po = root / 'resources/i18n/ru.po'
data = po.read_text('utf-8')
for en, ru in [
    (title, 'Duo Wide — расширенный обзор'),
    (desc, 'Расширяет обзор по ширине окна без растяжения. Отключите поворот, полную эмуляцию кадрового буфера и широкоформатные читы. По краям объекты могут внезапно появляться.'),
    (warn, 'При этих настройках Duo Wide неактивен.')
]:
    if f'msgid "{en}"' in data:
        raise SystemExit('Duplicate translation')
    data += f'\nmsgid "{en}"\nmsgstr "{ru}"\n'
changes[po] = data

for path, data in changes.items():
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data.encode('utf-8'))
print('Duo Wide applied to', len(changes), 'files')
