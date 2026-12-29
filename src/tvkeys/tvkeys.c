// tvkeys: helps an ordinary USB or Bluetooth keyboard.
// 1. A keyboard was connected: Kb gives it the English and the Russian layout.
// 2. The first letter typed on it: Kb puts the on-screen keyboard away, otherwise Enter would press the letter chosen there.
//    A remote has no letters, so with a remote the on-screen keyboard stays.
#include <dirent.h>
#include <fcntl.h>
#include <linux/input.h>
#include <poll.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/inotify.h>
#include <sys/ioctl.h>
#include <time.h>
#include <unistd.h>

#define MAXD 24
static struct pollfd F[MAXD + 1];
static int N = 1; // F[0] is inotify

static double now(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec + t.tv_nsec / 1e9; }
static int letter(int c) { return (c >= KEY_Q && c <= KEY_P) || (c >= KEY_A && c <= KEY_L) || (c >= KEY_Z && c <= KEY_M) || (c >= KEY_1 && c <= KEY_0); }
static int modifier(int c) { return c == KEY_LEFTSHIFT || c == KEY_RIGHTSHIFT || c == KEY_LEFTCTRL || c == KEY_RIGHTCTRL || c == KEY_LEFTALT || c == KEY_RIGHTALT || c == KEY_CAPSLOCK || c == KEY_SPACE || c == KEY_BACKSPACE; }

static void java(const char *arg) {
    if (fork()) return;
    setenv("CLASSPATH", "/system/system_ext/priv-app/KotikTv/KotikTv.apk", 1);
    execl("/system/bin/app_process", "app_process", "/system/bin", "dev.kotik.tv.Kb", arg, (char *)0);
    _exit(1);
}

static int add(const char *name) { // 1 if it is a keyboard with letters
    char p[64]; unsigned char k[KEY_MAX / 8 + 1] = {0};
    if (strncmp(name, "event", 5) || N > MAXD) return 0;
    snprintf(p, sizeof p, "/dev/input/%s", name);
    int f = open(p, O_RDONLY | O_NONBLOCK | O_CLOEXEC);
    if (f < 0) return 0;
    #define HAS(c) (k[(c) / 8] >> ((c) % 8) & 1)
    if (ioctl(f, EVIOCGBIT(EV_KEY, sizeof k), k) < 0 || !HAS(KEY_Q) || !HAS(KEY_M) || !HAS(KEY_SPACE)) { close(f); return 0; }
    F[N].fd = f; F[N++].events = POLLIN;
    return 1;
}

int main(void) {
    signal(SIGCHLD, SIG_IGN);
    F[0].fd = inotify_init1(IN_CLOEXEC | IN_NONBLOCK); F[0].events = POLLIN;
    inotify_add_watch(F[0].fd, "/dev/input", IN_CREATE | IN_ATTRIB);
    DIR *d = opendir("/dev/input"); struct dirent *e;
    while (d && (e = readdir(d))) add(e->d_name);
    if (d) closedir(d);
    double look = 0, hid = -9; int typing = 0; // typing: letters go one after another, the keyboard on the screen is already away
    for (;;) {
        int r = poll(F, N, look ? 500 : -1);
        if (look && now() > look) { // a new device: Android needs a moment to open it
            look = 0;
            while (N > 1) close(F[--N].fd);
            if ((d = opendir("/dev/input"))) { while ((e = readdir(d))) add(e->d_name); closedir(d); }
            if (N > 1) java("layouts");
            continue;
        }
        if (r <= 0) continue;
        if (F[0].revents) { char b[4096]; while (read(F[0].fd, b, sizeof b) > 0) {} look = now() + 2; }
        for (int i = 1; i < N; i++) {
            if (!F[i].revents) continue;
            struct input_event v; ssize_t n;
            while ((n = read(F[i].fd, &v, sizeof v)) == sizeof v) {
                if (v.type != EV_KEY || v.value != 1) continue;
                if (letter(v.code)) { if (!typing && now() - hid > 1) { hid = now(); java("hide"); } typing = 1; }
                else if (!modifier(v.code)) typing = 0;
            }
            if (n == 0 || F[i].revents & (POLLERR | POLLHUP)) { close(F[i].fd); F[i--] = F[--N]; }
        }
    }
}
