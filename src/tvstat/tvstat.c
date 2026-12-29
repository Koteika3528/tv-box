// tvstat: one connection = one block of text about load since the previous connection. Read only, for the debug overlay.
#define _GNU_SOURCE
#include <ctype.h>
#include <dirent.h>
#include <fcntl.h>
#include <glob.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/system_properties.h>
#include <sys/socket.h>
#include <time.h>
#include <unistd.h>

#define MAXP 4096
struct proc { int pid; unsigned long long t; };
static struct proc old[MAXP], cur[MAXP];
static int nold;

static int russian; // the language of the system, asked anew for every client
#define T(ru, en) (russian ? ru : en)
static double now(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec + t.tv_nsec / 1e9; }

static int slurp(const char *p, char *b, int n) {
    int f = open(p, O_RDONLY | O_CLOEXEC);
    if (f < 0) { b[0] = 0; return -1; }
    int r = read(f, b, n - 1);
    close(f);
    b[r > 0 ? r : 0] = 0;
    return r;
}
static long num(const char *pattern) { // first file that matches
    glob_t g;
    long v = -1;
    char b[64];
    if (!glob(pattern, 0, 0, &g) && g.gl_pathc && slurp(g.gl_pathv[0], b, sizeof b) > 0) v = atol(b);
    globfree(&g);
    return v;
}

// nanoseconds the video decoder of the GPU has worked for one process
static unsigned long long engine(int pid) {
    char d[64], p[320], b[4096];
    unsigned long long sum = 0;
    long seen[64];
    int ns = 0;
    snprintf(d, sizeof d, "/proc/%d/fdinfo", pid);
    DIR *D = opendir(d);
    if (!D) return 0;
    for (struct dirent *e; (e = readdir(D));) {
        if (!isdigit(e->d_name[0])) continue;
        snprintf(p, sizeof p, "%s/%s", d, e->d_name);
        slurp(p, b, sizeof b);
        char *c = strstr(b, "drm-client-id:"), *v = strstr(b, "drm-engine-video:");
        if (!c || !v) continue;
        long id = atol(c + 14);
        int i = 0;
        while (i < ns && seen[i] != id) i++;
        if (i < ns) continue;
        if (ns < 64) seen[ns++] = id;
        sum += strtoull(v + 17, 0, 10);
    }
    closedir(D);
    return sum;
}

static void report(int s) {
    static unsigned long long pt[17], pi[17], pvid, prx, ptx, psr, psw;
    static long prc6 = -1;
    static double pw;
    char b[16384], o[2048];
    int n = 0, cores = 0;
    double w = now(), dt = w - pw;
    unsigned long long tot[17] = {0}, idle[17] = {0}, all = 0;
    if (dt <= 0) dt = 1;
#define P(...) n += snprintf(o + n, sizeof o - n, __VA_ARGS__)
    slurp("/proc/stat", b, sizeof b);
    for (char *l = strtok(b, "\n"); l; l = strtok(0, "\n")) {
        if (strncmp(l, "cpu", 3)) break;
        int k = l[3] == ' ' ? 0 : atoi(l + 3) + 1;
        if (k > 16) continue;
        unsigned long long v[8] = {0};
        sscanf(strchr(l, ' '), "%llu %llu %llu %llu %llu %llu %llu %llu", v, v + 1, v + 2, v + 3, v + 4, v + 5, v + 6, v + 7);
        for (int i = 0; i < 8; i++) tot[k] += v[i];
        idle[k] = v[3] + v[4];
        if (k > cores) cores = k;
    }
    long mhz = num("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq");
    P(T("ЦП", "CPU"));
    for (int k = 0; k <= cores; k++) {
        double t = tot[k] - pt[k];
        int u = t > 0 ? (int)(100 - 100.0 * (idle[k] - pi[k]) / t + .5) : 0;
        P(k == 0 ? " %d%%  (" : k == cores ? "%d)" : "%d ", u);
        if (!k) all = tot[0] - pt[0];
        pt[k] = tot[k]; pi[k] = idle[k];
    }
    if (mhz > 0) P(T("  %ld МГц", "  %ld MHz"), mhz / 1000);
    long temp = -1;
    glob_t g;
    if (!glob("/sys/class/thermal/thermal_zone*/type", 0, 0, &g))
        for (size_t i = 0; i < g.gl_pathc; i++) {
            char t[64], f[256];
            slurp(g.gl_pathv[i], t, sizeof t);
            if (strncmp(t, "x86_pkg_temp", 12) && temp >= 0) continue;
            snprintf(f, sizeof f, "%.*s/temp", (int)(strlen(g.gl_pathv[i]) - 5), g.gl_pathv[i]);
            long v = num(f);
            if (v > 0) temp = v;
        }
    globfree(&g);
    if (temp > 0) P("  %ld°", temp / 1000);
    P("\n");

    // processes: the hungriest one and the video decoders
    int nc = 0, top = 0, hwpid = 0;
    unsigned long long best = 0, soft = 0;
    DIR *D = opendir("/proc");
    for (struct dirent *e; D && (e = readdir(D));) {
        if (!isdigit(e->d_name[0]) || nc == MAXP) continue;
        char p[300];
        snprintf(p, sizeof p, "/proc/%s/stat", e->d_name);
        if (slurp(p, b, 1024) <= 0) continue;
        char *r = strrchr(b, ')');
        unsigned long long ut = 0, st = 0;
        if (!r || sscanf(r + 2, "%*c %*d %*d %*d %*d %*d %*u %*u %*u %*u %*u %llu %llu", &ut, &st) != 2) continue;
        int pid = atoi(e->d_name);
        cur[nc] = (struct proc){pid, ut + st};
        unsigned long long was = ut + st;
        for (int i = 0; i < nold; i++) if (old[i].pid == pid) { was = old[i].t; break; }
        unsigned long long x = ut + st >= was ? ut + st - was : 0;
        if (x > best && pid != getpid()) { best = x; top = pid; }
        if (strstr(b, "(c2-ffmpeg") || strstr(b, "c2-ffmpeg")) { hwpid = pid; soft += x; }
        if (strstr(b, "swcodec")) soft += x;
        nc++;
    }
    if (D) closedir(D);
    if (!hwpid) { // comm is cut to 15 characters, the full name is in cmdline
        for (int i = 0; i < nc; i++) {
            char p[64];
            snprintf(p, sizeof p, "/proc/%d/cmdline", cur[i].pid);
            slurp(p, b, 256);
            if (strstr(b, "c2-ffmpeg")) {
                hwpid = cur[i].pid;
                for (int k = 0; k < nold; k++) if (old[k].pid == hwpid) soft += cur[i].t - old[k].t;
                break;
            }
        }
    }
    memcpy(old, cur, sizeof(struct proc) * nc);
    nold = nc;
    if (top && all) {
        char p[64];
        snprintf(p, sizeof p, "/proc/%d/cmdline", top);
        if (slurp(p, b, 256) <= 0) { snprintf(p, sizeof p, "/proc/%d/comm", top); slurp(p, b, 64); b[strcspn(b, "\n")] = 0; }
        char *q = strrchr(b, '/');
        P(T("Больше всех: %.40s %d%%\n", "Busiest: %.40s %d%%\n"), q ? q + 1 : b, (int)(100.0 * best / all + .5));
    }
    slurp("/proc/meminfo", b, sizeof b);
    char *a = strstr(b, "MemTotal:"), *c = strstr(b, "MemAvailable:");
    if (a && c) P(T("ОЗУ %.1f из %.1f ГБ\n", "RAM %.1f of %.1f GB\n"), (atol(a + 9) - atol(c + 13)) / 1048576.0, atol(a + 9) / 1048576.0);

    long rc6 = num("/sys/class/drm/card*/gt/gt0/rc6_residency_ms"), gf = num("/sys/class/drm/card*/gt/gt0/rps_act_freq_mhz");
    if (rc6 >= 0) {
        int u = prc6 >= 0 ? (int)(100 - (rc6 - prc6) / dt / 10) : 0;
        P(T("Видеочип %d%%  %ld МГц\n", "GPU %d%%  %ld MHz\n"), u < 0 ? 0 : u > 100 ? 100 : u, gf < 0 ? 0 : gf);
        prc6 = rc6;
    }
    unsigned long long vid = hwpid ? engine(hwpid) : 0;
    int hv = vid > pvid ? (int)((vid - pvid) / dt / 1e7 + .5) : 0, sv = all ? (int)(100.0 * soft / all + .5) : 0;
    if (hv > 0) P(T("Видео: декодер чипа %d%%, процессор %d%%\n", "Video: chip decoder %d%%, CPU %d%%\n"), hv, sv);
    else if (sv > 2) P(T("Видео: только процессор %d%%\n", "Video: CPU only %d%%\n"), sv);
    else P(T("Видео: не идёт\n", "Video: not playing\n"));
    pvid = vid;

    unsigned long long rx = 0, tx = 0, sr = 0, sw = 0;
    slurp("/proc/net/dev", b, sizeof b);
    for (char *l = strtok(b, "\n"); l; l = strtok(0, "\n")) {
        char i[32];
        unsigned long long x, y;
        if (sscanf(l, " %31[^:]: %llu %*u %*u %*u %*u %*u %*u %*u %llu", i, &x, &y) == 3 && (!strncmp(i, "eth", 3) || !strncmp(i, "wlan", 4))) { rx += x; tx += y; }
    }
    P(T("Сеть ↓ %.1f  ↑ %.1f Мбит/с\n", "Network ↓ %.1f  ↑ %.1f Mbit/s\n"), prx && rx >= prx ? (rx - prx) * 8 / dt / 1e6 : 0, ptx && tx >= ptx ? (tx - ptx) * 8 / dt / 1e6 : 0);
    prx = rx; ptx = tx;
    slurp("/proc/diskstats", b, sizeof b);
    for (char *l = strtok(b, "\n"); l; l = strtok(0, "\n")) {
        char i[32];
        unsigned long long x, y;
        if (sscanf(l, "%*d %*d %31s %*u %*u %llu %*u %*u %*u %llu", i, &x, &y) == 3 && ((!strncmp(i, "sd", 2) && !i[3]) || (!strncmp(i, "nvme", 4) && !strchr(i, 'p')))) { sr += x; sw += y; }
    }
    P(T("Диск чтение %.1f  запись %.1f МБ/с\n", "Disk read %.1f  write %.1f MB/s\n"), psr ? (sr - psr) * 512 / dt / 1e6 : 0, psw ? (sw - psw) * 512 / dt / 1e6 : 0);
    psr = sr; psw = sw; pw = w;
    if (send(s, o, n, MSG_NOSIGNAL) < 0) return;
}

int main(void) {
    const char *e = getenv("ANDROID_SOCKET_tvstat");
    signal(SIGPIPE, SIG_IGN);
    if (!e || listen(atoi(e), 2)) return 1;
    for (;;) {
        int c = accept4(atoi(e), 0, 0, SOCK_CLOEXEC);
        char lang[92] = "";
        if (!__system_property_get("persist.sys.locale", lang)) __system_property_get("ro.product.locale", lang);
        russian = !strncmp(lang, "ru", 2);
        if (c < 0) continue;
        report(c);
        close(c);
    }
}
