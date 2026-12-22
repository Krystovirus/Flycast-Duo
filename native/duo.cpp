// SPDX-License-Identifier: GPL-2.0-or-later
#include "duo.h"
#include "ui/gui.h"
#include "reios/reios.h"
#include "cfg/option.h"
#include "achievements/achievements.h"
#include <jni.h>
#include <arpa/inet.h>
#include "network/ggpo.h"
namespace ggpo { int duoPing(); }
#include <array>
#include <mutex>
#include <chrono>
#include <vector>
#include <cstdlib>
#include <cstring>
#include <cstdio>
#include <unistd.h>
#include <fcntl.h>
#include <sys/stat.h>
namespace duo {
using Lock=std::lock_guard<std::mutex>;
struct Slot {
    std::string path;
    int mounts=0;
    bool valid=false;
    std::array<unsigned char,1536> pixels{};
};
static std::mutex guard;
static std::array<Slot,8> slots;
static std::string gameId,stats,guideHint;
static constexpr int size=131072;

void Lease::mount(int bus,int port) {
    if(bus<0||bus>=4||port<0||port>1||index>=0) return;
    Lock lock(guard);
    index=bus*2+port;
    auto& s=slots[index]; s.mounts++; s.valid=false; s.path.clear();
}
void Lease::path(const std::string& value) {
    if(index>=0) {Lock lock(guard);slots[index].path=value;}
}
Lease::~Lease(){
    if(index>=0){ Lock lock(guard); auto& s=slots[index];s.mounts--;s.valid=false; }
}
void display(int i,const unsigned char* p) {
    if(i<0||i>=8) return;
    Lock lock(guard);
    auto& s=slots[i];
    for(int k=0;k<1536;k++) s.pixels[k]=(p[k]==0);
    s.valid=true;
}
void title(const std::string& id) {
    Lock lock(guard);
    guideHint.clear();
    if(!id.empty()){
        if(!settings.platform.isConsole()) guideHint="@arcade";
        else {
            if(!settings.content.gameId.empty())
                guideHint.assign(ip_meta.software_name,strnlen(ip_meta.software_name,sizeof(ip_meta.software_name)));
            guideHint+="\n"+settings.content.title+"\n"+settings.content.fileName;
        }
    }
    if(gameId==id) return;
    gameId=id;stats.clear();
    for(auto& s:slots) s.valid=false;
}
void sample(unsigned frames,bool playing) {
    using namespace std::chrono;
    static auto last=steady_clock::now();
    static unsigned old=0;
    auto now=steady_clock::now();
    auto ms=duration_cast<milliseconds>(now-last).count();
    if(ms<700) return;
    unsigned fps=frames>=old?unsigned((frames-old)*1000.0/ms+0.5):0;
    last=now; old=frames;
    std::string t;
    if(playing) {
        if(fps>0 && fps<500) t=std::to_string(fps)+" FPS    ";
        t+="SLOT "+std::to_string(int(config::SavestateSlot)+1);
#ifdef USE_RACHIEVEMENTS
        if(achievements::isActive()) {
            auto g=achievements::getCurrentGame();
            t+="    RA "+std::to_string(g.unlockedAchievements)+"/"+std::to_string(g.totalAchievements);
        }
#endif
    }
    Lock lock(guard);stats=t;
}
static bool idle(){
    if(!gameId.empty()) return false;
    for(const auto& s:slots) if(s.mounts!=0) return false;
    return true;
}
static bool readCard(const std::string& path, unsigned char* out){
    if(path.empty() || path.front()!='/') return false;
    int fd=open(path.c_str(),O_RDONLY|O_NOFOLLOW|O_CLOEXEC);
    if(fd<0) return false;
    struct stat st{};
    bool good=fstat(fd,&st)==0 && S_ISREG(st.st_mode) && st.st_size==size;
    int offset=0;
    while(good && offset<size) {
        auto n=read(fd,out+offset,size-offset);
        if(n<=0) good=false; else offset+=int(n);
    }
    close(fd);return good;
}
#define DUO(n) Java_com_flycast_emulator_Duo_##n
extern "C" JNIEXPORT jboolean JNICALL DUO(live)(JNIEnv* e,jclass,jint i,jbyteArray dest) {
    Lock lock(guard);
    if(i<0||i>=8||!slots[i].valid||e->GetArrayLength(dest)!=1536) return false;
    e->SetByteArrayRegion(dest,0,1536,reinterpret_cast<const jbyte*>(slots[i].pixels.data()));
    return true;
}
static jbyteArray bytes(JNIEnv* e,const void* p,size_t len) {
    auto arr=e->NewByteArray(len);
    if(arr && len) e->SetByteArrayRegion(arr,0,len,static_cast<const jbyte*>(p));
    return arr;
}
extern "C" JNIEXPORT jbyteArray JNICALL DUO(status)(JNIEnv* e,jclass,jint field) {
    Lock lock(guard);
    auto &s=field==0?gameId:field==2?guideHint:stats;
    return bytes(e,s.data(),s.size());
}
extern "C" JNIEXPORT jbyteArray JNICALL DUO(card)(JNIEnv* e,jclass,jint i) {
    Lock lock(guard);
    if(i<0||i>=8||!idle()) return nullptr;
    std::vector<unsigned char> data(size);
    return readCard(slots[i].path,data.data())?bytes(e,data.data(),size):nullptr;
}
// Serialize with OnSetup, including the first file read. No more than one
// process owns this app's private data. Never modify a mounted VMU.
extern "C" JNIEXPORT jboolean JNICALL DUO(commit)(JNIEnv* e,jclass,jint i,jbyteArray before,jbyteArray after) {
    if(i<0||i>=8||e->GetArrayLength(before)!=size||e->GetArrayLength(after)!=size) return false;
    Lock lock(guard);
    if(!idle()) return false;
    const auto& path=slots[i].path;
    std::vector<unsigned char> disk(size),saved(size),work(size);
    e->GetByteArrayRegion(before,0,size,reinterpret_cast<jbyte*>(saved.data()));
    e->GetByteArrayRegion(after,0,size,reinterpret_cast<jbyte*>(work.data()));
    if(e->ExceptionCheck()||!readCard(path,disk.data())||disk!=saved) return false;
    std::string tmp=path+".duo-XXXXXX";
    int fd=mkstemp(&tmp[0]);
    if(fd<0) return false;
    int n=0;
    while(n<size) {
        auto v=write(fd,work.data()+n,size-n);
        if(v<=0) break;
        n+=int(v);
    }
    bool ok=n==size && fsync(fd)==0;
    if(close(fd)!=0) ok=false;
    if(ok && readCard(path,disk.data()) && disk==saved && rename(tmp.c_str(),path.c_str())==0) return true;
    unlink(tmp.c_str());return false;
}

// The Java lobby can arm only the NEXT launch. Apply after both global and
// per-title settings loads without saving these choices to emu.cfg.
struct Match {
    int state=0, delay=0, axes=0;
    bool p1=false, loading=false;
    std::string endpoint;
};
static Match match;
extern "C" JNIEXPORT jboolean JNICALL DUO(arm)(JNIEnv* e,jclass,jstring address,jint port,jboolean host,jint delay,jint axes) {
    Lock lock(guard);
    if(match.loading || !idle()) return false;
    if(!address){match=Match{};return true;}
    if(port<1||port>65535||delay<0||delay>20||axes<0||axes>2) return false;
    const char* ip=e->GetStringUTFChars(address,nullptr);
    if(!ip) return false;
    struct in_addr parsed{};
    bool good=inet_pton(AF_INET,ip,&parsed)==1;
    if(good) {
        match.endpoint=std::string(ip)+":"+std::to_string(port);
        match.delay=delay; match.axes=axes; match.p1=host; match.state=1;
    }
    e->ReleaseStringUTFChars(address,ip);
    return good;
}
void beginLaunch(bool content) {
    Lock lock(guard);
    match.loading=true;
    if(content && match.state==1) match.state=2;
    else match.state=0;
}
void endLaunch() {
    Lock lock(guard);
    match=Match{};
}
bool temporaryCards(){
    Lock lock(guard);
    return match.state==2;
}
void applyNetwork() {
    Lock lock(guard);
    if(match.state!=2) return;
    config::GGPOEnable.override(true);
    config::NetworkEnable.override(false);
    config::BattleCableEnable.override(false);
    config::EnableUPnP.override(false);
    config::ActAsServer.override(match.p1);
    config::NetworkServer.override(match.endpoint);
    config::GGPODelay.override(match.delay);
    config::GGPOAnalogAxes.override(match.axes);
    config::GGPOChat.override(true);
    if(settings.platform.isConsole()){
        for(int p=0;p<4;p++){
            config::MapleMainDevices[p].override(p<2 ? MDT_SegaController : MDT_None);
            config::MapleExpansionDevices[p][0].override(p<2 ? MDT_SegaVMU : MDT_None);
            config::MapleExpansionDevices[p][1].override(MDT_None);
        }
    }
}
extern "C" JNIEXPORT jint JNICALL DUO(matchState)(JNIEnv*,jclass) {
    Lock lock(guard);return match.state;
}
extern "C" JNIEXPORT jint JNICALL DUO(ping)(JNIEnv*,jclass) {
    return ggpo::duoPing();
}
extern "C" JNIEXPORT void JNICALL DUO(quickChat)(JNIEnv*,jclass,jint line) {
    gui_runOnUiThread([line](){
        const char* messages[]={"Hello!","Ready","Nice!","GG","Rematch?"};
        if(line>=0 && line<5 && settings.network.online && ggpo::active())
            ggpo::sendChatMessage(config::ActAsServer ? 0 : 1,messages[line]);
    });
}
extern "C" JNIEXPORT void JNICALL DUO(action)(JNIEnv*,jclass,jint op) {
    gui_runOnUiThread([op](){
        if(op==0){gui_open_settings();return;}
        if(settings.network.online || temporaryCards()) return;
        if(op==1){gui_togglePause();return;}
        if(op==7 && achievements::isActive()) {
            if(gui_state==GuiState::Closed) gui_open_settings();
            if(gui_state==GuiState::Commands) gui_setState(GuiState::Achievements);
            return;
        }
        if(gui_state!=GuiState::Closed) return;
        switch(op) {
            case 2: gui_saveState();break;
            case 3: if(!settings.raHardcoreMode) gui_loadState();break;
            case 4: gui_cycleSaveStateSlot(1);break;
            case 5: if(!settings.raHardcoreMode) settings.input.fastForwardMode=!settings.input.fastForwardMode;break;
            case 6: gui_takeScreenshot();break;
        }
    });
}
}
