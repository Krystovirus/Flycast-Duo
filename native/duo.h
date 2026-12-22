// SPDX-License-Identifier: GPL-2.0-or-later
#pragma once
#include <string>
namespace duo {
struct Lease {
    int index=-1;
    void mount(int bus,int port);
    void path(const std::string& value);
    ~Lease();
};
void beginLaunch(bool content);
void endLaunch();
void applyNetwork();
bool temporaryCards();
void display(int index,const unsigned char* pixels);
void title(const std::string& id);
void sample(unsigned frames,bool playing);
}
