// SPDX-License-Identifier: GPL-2.0-or-later
// Two independent processes use Flycast's exact GGPO sources and a deterministic input stream.
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <thread>
#include <chrono>
#include <ggponet.h>
static GGPOSession *session;
static bool ready, gotMessage, gotInput;
static int role,frame;
static bool advance(int){
    unsigned char input[2]={}; int flags=0;
    if(ggpo_synchronize_input(session,input,sizeof input,&flags)!=GGPO_OK)return false;
    if(!flags && input[0]==17 && input[1]==34)gotInput=true;
    ++frame;
    return ggpo_advance_frame(session)==GGPO_OK;
}
int main(int argc,char** argv){
    if(argc!=4)return 10;
    role=std::atoi(argv[1]);
    GGPOSessionCallbacks cb{};
    cb.begin_game=[](const char*){return true;};
    cb.on_event=[](GGPOEvent* e){if(e->code==GGPO_EVENTCODE_RUNNING)ready=true;return true;};
    cb.on_message=[](unsigned char *p,int n){if(n==1 && *p==3-role)gotMessage=true;};
    cb.save_game_state=[](unsigned char** b,int* n,int* check,int f){
        *n=sizeof frame;*b=(unsigned char*)std::malloc(*n);
        std::memcpy(*b,&frame,*n);*check=frame;return true;
    };
    cb.load_game_state=[](unsigned char* b,int n){std::memcpy(&frame,b,sizeof frame);return true;};
    cb.free_buffer=[](void* b){std::free(b);};
    cb.advance_frame=advance;
    unsigned char verify[32]={1,2,3};
    if(ggpo_start_session(&session,&cb,"DUO TEST",2,1,std::atoi(argv[2]),verify,sizeof verify)!=GGPO_OK)return 11;
    GGPOPlayer player{sizeof(GGPOPlayer),GGPO_PLAYERTYPE_LOCAL,role};
    GGPOPlayerHandle local,remote;
    if(ggpo_add_player(session,&player,&local)!=GGPO_OK)return 12;
    player.type=GGPO_PLAYERTYPE_REMOTE;player.player_num=3-role;
    std::strcpy(player.u.remote.ip_address,"127.0.0.1");
    player.u.remote.port=std::atoi(argv[3]);
    if(ggpo_add_player(session,&player,&remote)!=GGPO_OK)return 13;
    for(int i=0;i<1300;i++){
        if(ggpo_idle(session,0)!=GGPO_OK)return 14;
        if(ready){
            unsigned char code=role,input=role*17;
            if(i%12==0)ggpo_send_message(session,&code,1,true);
            if(ggpo_add_local_input(session,local,&input,1)==GGPO_OK && !advance(0))return 15;
            if(frame>=80 && gotInput && gotMessage)break;
        }
        std::this_thread::sleep_for(std::chrono::milliseconds(8));
    }
    printf("GGPO P%d running=%d frames=%d inputs=%d chat=%d\n",role,ready,frame,gotInput,gotMessage);
    ggpo_close_session(session);
    return ready&&gotInput&&gotMessage&&frame>=64?0:16;
}
