// SPDX-License-Identifier: GPL-2.0-or-later
// Included by adreno.cpp. Only import the metadata and the library it names.
// A ZIP entry is never used directly as an output path.
#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>
#include <dirent.h>
#include <memory>
#include <array>
#include <cstdio>
#include <cstdlib>

static bool duoLibraryName(const std::string& name) {
    return name.size()>3 && name.size()<=128 && name.front()!='.'
        && name.compare(name.size()-3,3,".so")==0
        && name.find("..")==std::string::npos
        && name.find_first_not_of("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789._+-")==std::string::npos;
}

static void duoRead(ArchiveFile& f, void *target, size_t count) {
    auto p=static_cast<unsigned char*>(target);
    while(count) {
        size_t got=f.Read(p,static_cast<unsigned>(count));
        if(got==0 || got>count)throw FlycastException("Incomplete ZIP entry");
        count-=got; p+=got;
    }
}

static void duoEnd(ArchiveFile& f) {
    unsigned char byte;
    if(f.Read(&byte,1)!=0)throw FlycastException("Bad ZIP entry or CRC");
}

static void duoRecover(const std::string& base){
    if(base.empty())return;
    std::string dest=base+"/gpu_driver";
    struct stat st{};
    if(lstat(dest.c_str(),&st)!=0)
        rename((dest+".previous").c_str(),dest.c_str());
}

struct DuoDriverStage {
    std::string dir;
    explicit DuoDriverStage(const std::string& base):dir(base+"/gpu-incoming-XXXXXX") {
        if(!mkdtemp(dir.data()))throw FlycastException("Cannot stage GPU driver");
    }
    void commit(const std::string& dest) {
        // A running Vulkan context can keep using its mapped library until reset.
        // On Android 8+ the app-private directory resides on the same filesystem.
        struct stat st{};
        std::string prior=dest+".previous";
        bool exists=lstat(dest.c_str(),&st)==0;
        if(exists && (!S_ISDIR(st.st_mode)||rename(dest.c_str(),prior.c_str())!=0))
            throw FlycastException("Cannot replace GPU driver. Previous package kept.");
        if(rename(dir.c_str(),dest.c_str())!=0){
            if(exists)rename(prior.c_str(),dest.c_str());
            throw FlycastException("Cannot install GPU driver");
        }
        if(exists)dir.swap(prior);
        else dir.clear();
    }
    ~DuoDriverStage(){
        if(dir.empty())return;
        if(DIR *d=opendir(dir.c_str())){
            while(auto *entry=readdir(d)){
                if(!strcmp(entry->d_name,".")||!strcmp(entry->d_name,".."))continue;
                unlinkat(dirfd(d),entry->d_name,0);
            }
            closedir(d);
        }
        rmdir(dir.c_str());
    }
};

static void duoInstall(ZipArchive& zip,const std::string& base,int deviceApi) {
    if(base.empty())throw FlycastException("Missing app data directory");
    std::unique_ptr<ArchiveFile> mf(zip.OpenFile("meta.json"));
    if(!mf||mf->length()==0||mf->length()>4096)
        throw FlycastException("Expected root meta.json (max 4 KiB) in a driver ZIP");
    std::string raw(mf->length(),'\0');
    duoRead(*mf,raw.data(),raw.size());
    duoEnd(*mf);
    auto j=json::parse(raw,nullptr,false);
    if(!j.is_object()||!j["libraryName"].is_string()||!j["name"].is_string())
        throw FlycastException("Missing driver name or libraryName in meta.json");
    std::string lib=j["libraryName"].get<std::string>();
    std::string title=j["name"].get<std::string>();
    if(!duoLibraryName(lib)||title.empty()||title.size()>256||title.find('\0')!=std::string::npos)
        throw FlycastException("Invalid GPU driver metadata");
    if(j.count("minApi") && (!j["minApi"].is_number_integer()||j["minApi"]<0||j["minApi"]>deviceApi))
        throw FlycastException("Unsupported driver minApi for this Android version");
    std::unique_ptr<ArchiveFile> binary(zip.OpenFile(lib.c_str()));
    if(!binary||binary->length()<64||binary->length()>256u*1024*1024)
        throw FlycastException("Missing or invalid driver library (max 256 MiB)");
    std::array<unsigned char,32768> buf;
    duoRead(*binary,buf.data(),64);
    if(memcmp(buf.data(),"\x7f" "ELF\x02\x01\x01",7)!=0||buf[16]!=3||buf[17]!=0||buf[18]!=183||buf[19]!=0)
        throw FlycastException("Expected a 64-bit ARM Android shared library");
    DuoDriverStage stage(base);
    using FilePtr=std::unique_ptr<FILE,decltype(&fclose)>;
    FilePtr out(fopen((stage.dir+"/"+lib).c_str(),"wb"),fclose);
    if(!out||fwrite(buf.data(),1,64,out.get())!=64)throw FlycastException("Cannot stage driver library");
    size_t left=binary->length()-64;
    while(left) {
        size_t n=left>buf.size()?buf.size():left;
        duoRead(*binary,buf.data(),n);
        if(fwrite(buf.data(),1,n,out.get())!=n)throw FlycastException("Cannot write driver library");
        left-=n;
    }
    duoEnd(*binary);
    if(fclose(out.release())!=0)throw FlycastException("Cannot finish driver library");
    FilePtr meta(fopen((stage.dir+"/meta.json").c_str(),"wb"),fclose);
    if(!meta||fwrite(raw.data(),1,raw.size(),meta.get())!=raw.size()||fclose(meta.release())!=0)
        throw FlycastException("Cannot save driver metadata");
    duoRecover(base);
    stage.commit(base+"/gpu_driver");
}
