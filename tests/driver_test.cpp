// SPDX-License-Identifier: GPL-2.0-or-later
// Exercise the real validation / staging logic with synthetic archive streams.
// No driver code is loaded or executed.
#include "json.hpp"
#include <cassert>
#include <cstring>
#include <fstream>
#include <map>
#include <stdexcept>
using nlohmann::json;
using FlycastException=std::runtime_error;

struct ArchiveFile {
    std::string bytes;
    size_t off=0;
    bool bad;
    size_t length() const { return bytes.size(); }
    unsigned Read(void *dst,unsigned max) {
        size_t n=std::min<size_t>(max,std::min<size_t>(257,bytes.size()-off));
        if(!n&&bad)return unsigned(-1);
        memcpy(dst,bytes.data()+off,n);off+=n;return n;
    }
};
struct ZipArchive {
    std::map<std::string,std::string> files;
    bool bad=false;
    ArchiveFile *OpenFile(const char *n){
        return files.count(n)?new ArchiveFile{files.at(n),0,bad&&strcmp(n,"meta.json")!=0}:nullptr;
    }
};
#include "../native/duo_driver.inc"

int main(){
    char path[]="/tmp/duo-test-XXXXXX";
    assert(mkdtemp(path));
    std::string root=path;
    std::string name="libvulkan_freedreno.so";
    std::string binary(100000,'x');
    memcpy(binary.data(),"\x7f" "ELF\x02\x01\x01",7);
    memcpy(binary.data()+16,"\x03\x00\xb7\x00",4);
    json meta={{"name","turnip-probe"},{"minApi",28},{"libraryName",name}};
    ZipArchive ok;
    ok.files={{"meta.json",meta.dump()},{name,binary},{"extra","ignored"}};
    auto current=[&](){
        std::ifstream input(root+"/gpu_driver/"+name,std::ios::binary);
        return std::string(std::istreambuf_iterator<char>(input),{});
    };
    duoInstall(ok,root,34);
    assert(current()==binary);
    assert(access((root+"/gpu_driver/extra").c_str(),F_OK)!=0);
    for(int i=0;i<8;i++){
        auto bad=ok;
        json m=meta;
        switch(i){
            case 0: m["minApi"]=40;break;
            case 1: m["libraryName"]="../bad.so";break;
            case 2: m.erase("name");break;
            case 3: bad.files[name][18]=62;break;
            case 4: bad.files.erase(name);break;
            case 5: bad.bad=true;break;
            case 6: bad.files[name].resize(7);break;
            case 7: m["libraryName"]=false;break;
        }
        bad.files["meta.json"]=m.dump();
        bool rejected=false;
        try { duoInstall(bad,root,34); } catch(const FlycastException&){rejected=true;}
        assert(rejected&&current()==binary);
    }
    assert(!rename((root+"/gpu_driver").c_str(),(root+"/gpu_driver.previous").c_str()));
    duoRecover(root);
    assert(current()==binary);
    ok.files[name].back()='y';
    duoInstall(ok,root,34);
    assert(current()==ok.files[name]);
    unlink((root+"/gpu_driver/"+name).c_str());
    unlink((root+"/gpu_driver/meta.json").c_str());
    assert(!rmdir((root+"/gpu_driver").c_str()));
    assert(!rmdir(root.c_str()));
    puts("PASS: GPU package staging, ARM64 check, minApi, CRC failure, prior driver retention, recovery and update");
}
