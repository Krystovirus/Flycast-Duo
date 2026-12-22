# SPDX-License-Identifier: GPL-2.0-or-later
"""Expose Flycast's AdrenoTools loader on the Video tab for Android arm64."""

def apply(root, change):
    about=root/"core/ui/settings_about.cpp"
    video=root/"core/ui/settings_video.cpp"
    adreno=root/"core/rend/vulkan/adreno.cpp"
    data=adreno.read_text("utf8")
    a=data.index('\tstd::string fullPath = getFilesPath() + DRIVER_PATH;',data.index("void uploadCustomGpuDriver"))
    b=data.index('\n}\n',a)
    extract=data[a:b]
    if "archive.OpenFileByIndex(i)" not in extract: raise SystemExit("Review Flycast ZIP loader")
    change(adreno,[
        ('#include <dlfcn.h>', '#include <dlfcn.h>\n#include <android/api-level.h>\n#include <cstring>'),
        ('static json loadDriverMeta()\n{','''#include "duo_driver.inc"
static std::string activePackage;
const std::string& duoLoadedPackage() { return activePackage; }
static json loadDriverMeta()
{
    duoRecover(getFilesPath());'''),
        ('\treturn name;\n}', '\treturn duoLibraryName(name) ? name : std::string();\n}'),
        ('\t// If the user has selected a custom driver','\tactivePackage.clear();\n\t// If the user has selected a custom driver'),
        ('\t\t\tif (libvulkanHandle == nullptr) {','''            if (libvulkanHandle && !dlsym(libvulkanHandle, "vkGetInstanceProcAddr")) {
                dlclose(libvulkanHandle);
                libvulkanHandle = nullptr;
            }
            if (libvulkanHandle) {
                std::string description, vendor, version;
                if (!getCustomGpuDriverInfo(activePackage,description,vendor,version))
                    activePackage=libName;
            }
            if (libvulkanHandle == nullptr) {'''),
        ('void unloadVulkanDriver()\n{','void unloadVulkanDriver()\n{\n    activePackage.clear();'),
        (extract,'    duoInstall(archive, getFilesPath(), android_get_device_api_level());')
    ])
    text=about.read_text("utf8")
    a=text.index('#if defined(__ANDROID__)',text.index('void gui_settings_about()'))
    b=text.index('\n#endif',a)
    old=text[a:b]
    prefix='#if defined(__ANDROID__) && HOST_CPU == CPU_ARM64 && USE_VULKAN\n'
    if not old.startswith(prefix) or 'driverDirty' not in old: raise SystemExit("Review GPU controls")
    modal=old[old.index('\t\t\tif (driverDirty)'):]
    controls=prefix+'''    duoDriverSettings();
#endif
}

#if defined(__ANDROID__) && HOST_CPU == CPU_ARM64 && USE_VULKAN
void duoDriverSettings()
{
    const auto& lang=config::UILanguage.get();
    const bool ru=lang.find("ru")==0 || lang.find("uk")==0 || std::string(T("Yes"))=="Да";
    header(ru ? "Драйвер GPU · Turnip" : "GPU driver · Turnip");
    if (!isVulkan(config::RendererType)) {
        ImGui::TextWrapped("%s",ru ? "Выбери Vulkan для установки ZIP на Adreno." : "Choose Vulkan to install a ZIP for Adreno.");
        return;
    }
    {
        const auto& loaded=duoLoadedPackage();
        ImGui::TextWrapped("%s  %s",ru?"Загружен":"Loaded",
            !loaded.empty()?loaded.c_str():(ru?"Системный":"System"));
        ImGui::TextWrapped("%s",ru?
            "Только для Adreno. Устанавливай ZIP или .adpkg.zip только из доверенного источника. Изменения вступят в силу после перезапуска Vulkan.":
            "Adreno only. Only install a trusted ZIP or .adpkg.zip. Changes take effect after restarting Vulkan.");
        const char *fileSelectTitle = T("Select a custom GPU driver");
        {
            ImguiStyleVar _(ImGuiStyleVar_FramePadding, ScaledVec2(16, 10));
            static std::string name, description, vendor, version;
            static bool scanned=false, installed=false;
            if(!scanned || driverDirty) {
                installed=getCustomGpuDriverInfo(name,description,vendor,version);
                scanned=true;
            }
            if(installed)
                ImGui::TextWrapped("%s  %s  %s",ru?"Пакет":"Package", name.c_str(), version.c_str());
            if(ImGui::Button(ru?"Установить Turnip из ZIP":"Install Turnip from ZIP")) {
                if(!hostfs::addStorage(false, false, fileSelectTitle, customDriverCallback))
                    ImGui::OpenPopup(fileSelectTitle);
            }
            if(config::CustomGpuDriver || !loaded.empty()) {
                if(ImGui::Button(T("Use Default Driver"))) {
                    config::CustomGpuDriver=false;
                    driverDirty=true;
                }
            }
            if(installed && !config::CustomGpuDriver && ImGui::Button(ru?"Включить установленный драйвер":"Use installed driver")) {
                config::CustomGpuDriver=true;
                driverDirty=true;
            }
''' +modal
    change(about,[
        ('static bool driverDirty;','static bool driverDirty;\nvoid duoDriverSettings();\nconst std::string& duoLoadedPackage();'),
        ('} catch (const FlycastException& e) {\n\t\t\tgui_error(e.what());\n\t\t\tconfig::CustomGpuDriver = false;', '} catch (const std::exception& e) {\n\t\t\tgui_error(e.what());'),
        (old,controls)
    ])
    change(video,[('    header(T("Transparent Sorting"));',prefix+'''    extern void duoDriverSettings();
    duoDriverSettings();
#endif
    header(T("Transparent Sorting"));''')])
