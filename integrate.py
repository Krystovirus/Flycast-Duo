# SPDX-License-Identifier: GPL-2.0-or-later
"""Run once in a clean checkout. Require unique anchors rather than fuzzily applying changes."""
from pathlib import Path
import os, shutil, re
root=Path("upstream")
app=root/"shell/android-studio/flycast"
src=app/"src/main/java/com/flycast/emulator"
def change(p,pairs):
    data=p.read_text("utf8")
    for a,b in pairs:
        if data.count(a)!=1: raise SystemExit(f"{p}: review changed upstream anchor {a[:60]!r}")
        data=data.replace(a,b)
    p.write_text(data,encoding="utf-8")
version=Path("version.txt").read_text().strip()
build=int(os.environ.get('GITHUB_RUN_NUMBER','1'))
if not (0<build<100000000 and re.fullmatch(r"[a-z0-9.-]{1,36}",version)): raise ValueError()
version+=f"-duo.{build}"
code=270000000+build
Path('build-info.txt').write_text(f"{version}\n{code}\n")
change(app/"build.gradle.kts",[
 ('applicationId = "com.flycast.emulator"', 'applicationId = "io.github.krystovirus.flycastduo"\n        ndk { abiFilters += "arm64-v8a" }'),
 ('versionName = gitVersionName()',f'versionName = "{version}"'),('versionCode = 8',f'versionCode = {code}'),
 ('signingConfig = signingConfigs.getByName("release")','// Sign outside CI'),
 ('minSdk = 21','minSdk = 26'),
 ('arguments += "-DUSE_OPENMP=OFF"', 'arguments += "-DUSE_OPENMP=OFF"\n                arguments += "-DCMAKE_BUILD_TYPE=Release"')
])
change(app/"src/main/res/values/donottranslate.xml",[('>Flycast</string>', '>Flycast Duo</string>')])
change(src/'NativeGLActivity.java',[
 ('setContentView(mLayout);','setContentView(mLayout);\n        duo=new Duo(this,mLayout);'),
 ('private ViewGroup mLayout;',"""private Duo duo;
    @Override protected void onResume(){super.onResume(); if(duo!=null) duo.resume();}
    @Override protected void onPause(){if(duo!=null) duo.pause(); super.onPause();}
    @Override protected void onDestroy(){if(duo!=null) duo.destroy(); super.onDestroy();}
    @Override protected void onActivityResult(int request,int result,android.content.Intent intent){
        if(duo!=null && duo.result(request,result,intent)) return;
        super.onActivityResult(request,result,intent);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        return (duo!=null && duo.key(e)) || super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(android.view.MotionEvent e){
        return (duo!=null && duo.stick(e)) || super.dispatchGenericMotionEvent(e);
    }
    private ViewGroup mLayout;""")
])
for path in Path('java').glob('*.java'): shutil.copy(path,src)
change(root/'core/emulator.cpp',[
 ('void Emulator::loadGame(const char *path, LoadProgress *progress)', '#include "duo.h"\nvoid Emulator::loadGame(const char *path, LoadProgress *progress)'),
 ('\t\tconfig::Settings::instance().load(false);\n\t\tdc_reset(true);', '\t\tconfig::Settings::instance().load(false);\n\t\tduo::beginLaunch(path && *path);\n\t\tduo::applyNetwork();\n\t\tdc_reset(true);'),
 ('\tconfig::Settings::instance().load(true);','\tconfig::Settings::instance().load(true);\n\tduo::applyNetwork();'),
 ('\t\tsettings.content.reset();\n\t\tsettings.platform.system = DC_PLATFORM_DREAMCAST;', '\t\tduo::endLaunch();\n\t\tsettings.content.reset();\n\t\tsettings.platform.system = DC_PLATFORM_DREAMCAST;')
])
change(root/'core/network/ggpo.cpp',[
 ('void displayStats()\n{',"""int duoPing()
{
    std::unique_lock<std::recursive_mutex> lock(ggpoMutex,std::try_to_lock);
    if (!lock.owns_lock() || !ggpoSession || !synchronized) return -1;
    GGPONetworkStats info{};
    return ggpo_get_network_stats(ggpoSession, remotePlayer, &info)==GGPO_OK ? info.network.ping : -1;
}
void displayStats()
{""")
])
change(root/"core/hw/maple/maple_devs.cpp",[
 ('#include "maple_devs.h"','#include "maple_devs.h"\n#include "duo.h"'),
 ('struct maple_sega_vmu: maple_base\n{','struct maple_sega_vmu: maple_base\n{\n    duo::Lease duoLease;'),
 ('// Load existing vmu file if found','duoLease.mount(bus_id,bus_port);\n        if (duo::temporaryCards()) { initializeVmu(); return; }\n        // Load existing vmu file if found'),
 ('std::string wpath = hostfs::getVmuPath(logical_port, true);','std::string wpath = hostfs::getVmuPath(logical_port, true);\n        duoLease.path(wpath);')
])
change(root/"core/rend/osd.cpp",[
 ('void push_vmu_screen(int bus_id, int bus_port, u8* buffer)', '#include "duo.h"\nvoid push_vmu_screen(int bus_id, int bus_port, u8* buffer)'),
 ('u32 *p = &vmu_lcd_data[vmu_id][0];','duo::display(vmu_id,buffer);\n    u32 *p = &vmu_lcd_data[vmu_id][0];')
])
change(root/"core/ui/gui.cpp",[
 ('#include "gui.h"','#include "gui.h"\n#include "duo.h"'),
 ('game_started = true;', 'game_started = true;\n        duo::title(!settings.content.gameId.empty() ? settings.content.gameId : (settings.content.fileName.empty() ? "Dreamcast" : settings.content.fileName));'),
 ('game_started = false;', 'game_started = false;\n        duo::title("");'),
 ('void gui_draw_osd()\n{','void gui_draw_osd()\n{\n    duo::sample(MainFrameCount,game_started);')
])
with (root/'CMakeLists.txt').open('a', encoding="utf-8") as cm:
    cm.write("""
if(ANDROID)
    target_sources(flycast PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/../native/duo.cpp)
    target_include_directories(flycast PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/../native)
    add_subdirectory(../native duo-core)
endif()
""")
# Load the Russian catalog through Flycast's own UI preference, independent
# of the emulated console language and of both Presentation preferences.
change(root/"resources/resources.cmake", [
    ("resources/i18n/fr.po", "resources/i18n/fr.po\n\tresources/i18n/ru.po")
])
shutil.copyfile("native/ru.po", root/"resources/i18n/ru.po")
ru_res=app/"src/main/res/values-ru"
ru_res.mkdir(exist_ok=True)
shutil.copyfile("native/strings-ru.xml", ru_res/"strings.xml")
change(root/"core/ui/settings_general.cpp", [
    ('{ "English", "en" },', '{ "English", "en" },\n\t\t{ "Русский", "ru" },')
])
change(root/"core/oslib/i18n.cpp", [
    ('parseLocale(locale, language, country, variant);',
     'parseLocale(locale, language, country, variant);\n\tif (language == "ru") { country.clear(); variant.clear(); }')
])
import graphics
graphics.apply(root,change)
print("Flycast Duo",version,"ARM64 integration anchors OK")
