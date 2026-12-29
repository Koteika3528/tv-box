#define _GNU_SOURCE
// irmapd: learns buttons of an infrared remote and keeps the mapping across reboots.
// Talks a line protocol on a local socket (one client at a time):
//   STATUS          -> READY <n mappings> | NODEVICE
//   LEARN <keycode> -> OK <scancode> | DUP <scancode> <other keycode> | TIMEOUT | NODEVICE | ERR <why>
//   POWER           -> OK (acts like the power button of the remote: sleep or wake)
//   RESET           -> OK (custom buttons go away after the next receiver reload; the file is emptied)
#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <linux/input.h>
#include <poll.h>
#include <signal.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/un.h>
#include <time.h>
#include <unistd.h>

#define MAX_MAP 128
#define LEARN_MS 12000
#define QUIET_MS 350

struct entry { uint32_t scan; unsigned key; };
static struct entry map[MAX_MAP];
static int nmap;
static char mapfile[256] = "/data/misc/irmapd/map";
static const char *rcroot = "/sys/class/rc";

static long now_ms(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec * 1000L + t.tv_nsec / 1000000L;
}

static int load_map(void) {
    FILE *f = fopen(mapfile, "re");
    nmap = 0;
    if (!f) return 0;
    char line[64];
    while (nmap < MAX_MAP && fgets(line, sizeof line, f)) {
        unsigned scan, key;
        if (sscanf(line, "%x %u", &scan, &key) == 2 && key > 0 && key <= KEY_MAX)
            map[nmap++] = (struct entry){scan, key};
    }
    fclose(f);
    return nmap;
}

static int save_map(void) {
    char tmp[300];
    snprintf(tmp, sizeof tmp, "%s.new", mapfile);
    FILE *f = fopen(tmp, "we");
    if (!f) return -1;
    for (int i = 0; i < nmap; i++) fprintf(f, "%08x %u\n", map[i].scan, map[i].key);
    int bad = fflush(f) || fsync(fileno(f));
    bad |= fclose(f);
    if (bad || rename(tmp, mapfile)) { unlink(tmp); return -1; }
    return 0;
}

static int put(uint32_t scan, unsigned key) {
    for (int i = 0; i < nmap; i++)
        if (map[i].scan == scan) { map[i].key = key; return 0; }
    if (nmap == MAX_MAP) return -1;
    map[nmap++] = (struct entry){scan, key};
    return 0;
}

static int set_key(int fd, uint32_t scan, unsigned key) {
    struct input_keymap_entry e;
    memset(&e, 0, sizeof e);
    e.len = sizeof scan;
    e.keycode = key;
    memcpy(e.scancode, &scan, sizeof scan);
    return ioctl(fd, EVIOCSKEYCODE_V2, &e);
}

static void enable_protocols(const char *rc) {
    char p[400];
    static const char *const names[] = {"rc-5", "rc-6", "nec", "sony", "jvc", "sanyo", "sharp", "mce_kbd", "xmp"};
    snprintf(p, sizeof p, "%s/%s/protocols", rcroot, rc);
    for (size_t i = 0; i < sizeof names / sizeof *names; i++) {
        int fd = open(p, O_WRONLY | O_CLOEXEC);
        if (fd < 0) return;
        char w[24];
        int n = snprintf(w, sizeof w, "+%s", names[i]);
        if (write(fd, w, n) < 0 && errno != EINVAL) fprintf(stderr, "irmapd: %s: %s\n", w, strerror(errno));
        close(fd);
    }
}

// /sys/class/rc/rcN/inputM/eventK
static int open_receiver(void) {
    int fd = -1;
    DIR *r = opendir(rcroot);
    if (!r) return -1;
    for (struct dirent *a; fd < 0 && (a = readdir(r));) {
        if (strncmp(a->d_name, "rc", 2)) continue;
        char p[600];
        // HDMI-CEC also registers as rc: leave it to the CEC service.
        char drv[128] = "";
        snprintf(p, sizeof p, "%s/%s/uevent", rcroot, a->d_name);
        FILE *u = fopen(p, "re");
        if (u) {
            char l[128];
            while (fgets(l, sizeof l, u)) if (!strncmp(l, "DRV_NAME=", 9)) snprintf(drv, sizeof drv, "%s", l + 9);
            fclose(u);
        }
        if (!strncmp(drv, "cec", 3)) continue;
        snprintf(p, sizeof p, "%s/%s", rcroot, a->d_name);
        DIR *d = opendir(p);
        if (!d) continue;
        for (struct dirent *b; fd < 0 && (b = readdir(d));) {
            if (strncmp(b->d_name, "input", 5)) continue;
            snprintf(p, sizeof p, "%s/%s/%s", rcroot, a->d_name, b->d_name);
            DIR *e = opendir(p);
            if (!e) continue;
            for (struct dirent *c; fd < 0 && (c = readdir(e));)
                if (!strncmp(c->d_name, "event", 5)) {
                    char dev[300];
                    snprintf(dev, sizeof dev, "/dev/input/%s", c->d_name);
                    fd = open(dev, O_RDWR | O_CLOEXEC | O_NONBLOCK);
                }
            closedir(e);
        }
        closedir(d);
        if (fd >= 0) enable_protocols(a->d_name);
    }
    closedir(r);
    return fd;
}

static int apply(int fd) {
    int bad = 0;
    for (int i = 0; i < nmap; i++) bad += set_key(fd, map[i].scan, map[i].key) < 0;
    if (bad) fprintf(stderr, "irmapd: %d of %d buttons not applied\n", bad, nmap);
    return bad;
}

// Returns 1 and *scan, 0 on timeout, -1 when the receiver or the client has gone.
static int wait_scan(int fd, int client, int ms, uint32_t *scan) {
    long end = now_ms() + ms;
    for (;;) {
        long left = end - now_ms();
        if (left <= 0) return 0;
        struct pollfd p[2] = {{fd, POLLIN, 0}, {client, POLLRDHUP, 0}};
        int n = poll(p, 2, (int)left);
        if (n < 0 && errno == EINTR) continue;
        if (n < 0) return -1;
        if (p[1].revents) return -1;
        if (p[0].revents & (POLLERR | POLLHUP)) return -1;
        struct input_event ev;
        ssize_t r;
        while ((r = read(fd, &ev, sizeof ev)) == (ssize_t)sizeof ev)
            if (ev.type == EV_MSC && ev.code == MSC_SCAN) { *scan = (uint32_t)ev.value; return 1; }
        if (r < 0 && errno != EAGAIN && errno != EINTR) return -1;
    }
}

static void learn(int *fd, int client, unsigned key, char *out, size_t n) {
    uint32_t scan = 0, junk;
    if (*fd < 0) { snprintf(out, n, "NODEVICE"); return; }
    ioctl(*fd, EVIOCGRAB, 1);                      // the press must not also move the focus
    long hold = now_ms() + 3000;
    while (now_ms() < hold && wait_scan(*fd, client, QUIET_MS, &junk) == 1) {}  // previous button released
    int r = wait_scan(*fd, client, LEARN_MS, &scan);
    if (r == 1) {
        int dup = -1;
        for (int i = 0; i < nmap; i++) if (map[i].scan == scan && map[i].key != key) dup = i;
        if (dup >= 0) snprintf(out, n, "DUP %08x %u", scan, map[dup].key);
        else if (set_key(*fd, scan, key) < 0) snprintf(out, n, "ERR %s", strerror(errno));
        else if (put(scan, key)) snprintf(out, n, "ERR full");
        else if (save_map()) snprintf(out, n, "ERR save");
        else snprintf(out, n, "OK %08x", scan);
        hold = now_ms() + 3000;
        while (now_ms() < hold && wait_scan(*fd, client, QUIET_MS, &junk) == 1) {}
    } else snprintf(out, n, r ? "NODEVICE" : "TIMEOUT");
    ioctl(*fd, EVIOCGRAB, 0);
    if (r < 0) { close(*fd); *fd = -1; }
}

// evdev passes a written key to the system as if the receiver had sent it.
static int tap(int fd, unsigned key) {
    if (fd < 0) return -1;
    set_key(fd, 0xfffffffeu, key);                 // makes the device able to send this key
    struct input_event ev[4];
    memset(ev, 0, sizeof ev);
    ev[0].type = ev[2].type = EV_KEY;
    ev[0].code = ev[2].code = key;
    ev[0].value = 1;
    return write(fd, ev, sizeof ev) == (ssize_t)sizeof ev ? 0 : -1;
}

static void serve(int client, int *fd) {
    FILE *in = fdopen(dup(client), "r");
    if (!in) return;
    char line[64], out[96];
    while (fgets(line, sizeof line, in)) {
        unsigned key;
        if (*fd < 0 && (*fd = open_receiver()) >= 0) apply(*fd);
        if (!strncmp(line, "STATUS", 6)) {
            if (*fd < 0) snprintf(out, sizeof out, "NODEVICE");
            else snprintf(out, sizeof out, "READY %d", nmap);
        } else if (sscanf(line, "LEARN %u", &key) == 1) {
            if (key == 0 || key > KEY_MAX) snprintf(out, sizeof out, "ERR key");
            else learn(fd, client, key, out, sizeof out);
        } else if (!strncmp(line, "POWER", 5)) {
            snprintf(out, sizeof out, "%s", tap(*fd, KEY_POWER) ? "NODEVICE" : "OK");
        } else if (!strncmp(line, "RESET", 5)) {
            if (*fd >= 0) for (int i = 0; i < nmap; i++) set_key(*fd, map[i].scan, KEY_RESERVED);
            nmap = 0;
            snprintf(out, sizeof out, save_map() ? "ERR save" : "OK");
        } else snprintf(out, sizeof out, "ERR command");
        if (dprintf(client, "%s\n", out) < 0) break;
    }
    fclose(in);
}

// root, system and our own launcher; other apps may not press POWER or rewrite the remote
static int allowed(int client) {
    struct ucred u;
    socklen_t n = sizeof u;
    struct stat st;
    if (getsockopt(client, SOL_SOCKET, SO_PEERCRED, &u, &n)) return 0;
    if (u.uid == 0 || u.uid == 1000 || !getenv("ANDROID_SOCKET_irmapd")) return 1;
    return !stat("/data/data/dev.kotik.tv", &st) && st.st_uid == u.uid;
}

int main(int argc, char **argv) {
    int s = -1;
    signal(SIGPIPE, SIG_IGN);
    umask(0077);
    const char *given = getenv("ANDROID_SOCKET_irmapd");  // set by init
    if (given) s = atoi(given);
    else if (argc == 4) {
        struct sockaddr_un a = {.sun_family = AF_UNIX};
        snprintf(a.sun_path, sizeof a.sun_path, "%s", argv[1]);
        snprintf(mapfile, sizeof mapfile, "%s", argv[2]);
        rcroot = argv[3];
        s = socket(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC, 0);
        if (s < 0 || bind(s, (struct sockaddr *)&a, sizeof a)) { perror("bind"); return 1; }
    }
    if (s < 0 || listen(s, 2)) { perror("irmapd: socket"); return 1; }
    load_map();
    int fd = open_receiver();
    if (fd >= 0) apply(fd);
    for (;;) {
        int c = accept4(s, NULL, NULL, SOCK_CLOEXEC);
        if (c < 0) { if (errno == EINTR) continue; perror("accept"); return 1; }
        if (allowed(c)) serve(c, &fd);
        close(c);
    }
}
