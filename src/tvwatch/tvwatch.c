// tvwatch: ends background ARM programs that hang inside the ARM translator (libhoudini.so).
// The hang: one thread wants all others to stop (translation cache), they never do, and all of them call sched_yield() for ever.
// Every look counts sched_yield() of the running threads: tens of thousands a second is a hang, real work has almost none.
// Second kind of hang: one thread runs inside the translator without a single system call or pause. Seen on Google services after 10 minutes.
// Work never looks like that for SPIN looks in a row, so such a program is ended too.
// First look: the program is moved to one core, the screen keeps the others. Third look: it is ended, Android starts it again.
// The program on the screen is never touched (except Google services, which have no screen).
// Log: /data/tv/watch.log. Test: tvwatch -n prints and logs, but ends nothing.
#define _GNU_SOURCE
#include <ctype.h>
#include <dirent.h>
#include <fcntl.h>
#include <linux/perf_event.h>
#include <sched.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/stat.h>
#include <sys/syscall.h>
#include <time.h>
#include <unistd.h>

#define STEP 5     // seconds between looks
#define CPU_MIN 50  // % of one core
#define YIELDS 5000 // a second, by one thread  sched_yield is 24 in 64-bit and 158 in 32-bit programs
#define NEED 3      // looks in a row
#define SPIN 18     // looks in a row with one thread that never waited
#define PAUSE 60    // a program is not ended more often than this; after 5 times in an hour, PAUSE_LONG
#define PAUSE_LONG 600
#define LOG "/data/tv/watch.log"
#define MAXP 1024

struct proc { int pid, bad, seen, tid, spin; long waits; unsigned long long ut, st, start; };
static struct proc P[MAXP];
struct hist { char name[96]; double at[5]; };
static struct hist H[16];

static double now(void) { struct timespec t; clock_gettime(CLOCK_BOOTTIME, &t); return t.tv_sec + t.tv_nsec / 1e9; }

static int slurp(int pid, const char *f, char *b, int n) {
    char p[64]; snprintf(p, sizeof p, "/proc/%d/%s", pid, f);
    int d = open(p, O_RDONLY | O_CLOEXEC), r;
    if (d < 0) { b[0] = 0; return -1; }
    r = read(d, b, n - 1); close(d); b[r > 0 ? r : 0] = 0;
    return r;
}

static int translated(int pid) {
    char p[64], l[512]; int y = 0;
    snprintf(p, sizeof p, "/proc/%d/maps", pid);
    FILE *f = fopen(p, "re");
    if (!f) return 0;
    while (!y && fgets(l, sizeof l, f)) y = strstr(l, "/libhoudini.so") != NULL;
    fclose(f);
    return y;
}

static int trace_id(void) {
    static int id;
    char b[32]; int d;
    if (id) return id;
    id = -1;
    if ((d = open("/sys/kernel/tracing/events/raw_syscalls/sys_enter/id", O_RDONLY | O_CLOEXEC)) < 0) return id;
    int r = read(d, b, sizeof b - 1); close(d);
    if (r > 0) { b[r] = 0; id = atoi(b); }
    return id;
}

/** How many times the thread waited for something; -1 if it does not run now. */
static long waits(int pid, int tid) {
    char f[64], b[4096]; snprintf(f, sizeof f, "task/%d/status", tid);
    if (slurp(pid, f, b, sizeof b) <= 0 || !strstr(b, "State:\tR")) return -1;
    char *q = strstr(b, "\nvoluntary_ctxt_switches:"); return q ? atol(q + 25) : -1;
}

/** Does the same thread run since the last look without waiting once? */
static int spins(struct proc *p) {
    if (p->tid && waits(p->pid, p->tid) == p->waits) return ++p->spin;
    char d[64], f[64], b[512]; unsigned long long top = 0, ut, st;
    p->tid = p->spin = 0; snprintf(d, sizeof d, "/proc/%d/task", p->pid);
    DIR *t = opendir(d); struct dirent *e;
    if (!t) return 0;
    while ((e = readdir(t))) {
        int id = atoi(e->d_name); snprintf(f, sizeof f, "task/%d/stat", id);
        char *q = id && slurp(p->pid, f, b, sizeof b) > 0 ? strrchr(b, ')') : NULL;
        if (!q || q[2] != 'R' || sscanf(q + 2, "%*c %*d %*d %*d %*d %*d %*u %*u %*u %*u %*u %llu %llu", &ut, &st) != 2 || ut + st < top) continue;
        top = ut + st; p->tid = id;
    }
    closedir(t);
    if (p->tid) p->waits = waits(p->pid, p->tid);
    return 0;
}

/** The highest number of sched_yield() calls a second among the threads that run now. */
static long yields(int pid) {
    int fd[24], n = 0; char p[64], b[512]; long best = 0;
    snprintf(p, sizeof p, "/proc/%d/task", pid);
    DIR *d = opendir(p); struct dirent *e;
    if (!d) return 0;
    while (n < 24 && (e = readdir(d))) {
        int t = atoi(e->d_name); char f[64];
        if (!t) continue;
        snprintf(f, sizeof f, "task/%d/stat", t);
        char *q = slurp(pid, f, b, sizeof b) > 0 ? strrchr(b, ')') : NULL;
        if (!q || q[2] != 'R') continue;
        struct perf_event_attr a = {.type = PERF_TYPE_TRACEPOINT, .size = sizeof a, .config = trace_id(), .disabled = 1};
        int x = syscall(SYS_perf_event_open, &a, t, -1, -1, PERF_FLAG_FD_CLOEXEC);
        if (x < 0) continue;
        if (ioctl(x, PERF_EVENT_IOC_SET_FILTER, "id == 24 || id == 158") || ioctl(x, PERF_EVENT_IOC_ENABLE, 0)) { close(x); continue; }
        fd[n++] = x;
    }
    closedir(d);
    usleep(300000);
    for (int i = 0; i < n; i++) {
        unsigned long long c = 0;
        if (read(fd[i], &c, sizeof c) == sizeof c && (long)(c * 10 / 3) > best) best = c * 10 / 3;
        close(fd[i]);
    }
    return best;
}

static void one_core(int pid) {
    cpu_set_t c; char p[64]; struct dirent *e;
    CPU_ZERO(&c); CPU_SET(sysconf(_SC_NPROCESSORS_CONF) - 1, &c);
    snprintf(p, sizeof p, "/proc/%d/task", pid);
    for (int k = 0; k < 2; k++) { // twice: threads born meanwhile
        DIR *d = opendir(p);
        if (!d) return;
        while ((e = readdir(d))) if (atoi(e->d_name)) sched_setaffinity(atoi(e->d_name), sizeof c, &c);
        closedir(d);
    }
}

static void note(const char *what, const char *name, int cpu, long y) {
    struct stat s; char d[32]; time_t t = time(NULL);
    if (!stat(LOG, &s) && s.st_size > 200000) rename(LOG, LOG ".1");
    FILE *f = fopen(LOG, "ae");
    strftime(d, sizeof d, "%F %T", localtime(&t));
    if (f) { fprintf(f, "%s up %.0f %s %s cpu %d%% yields %ld/s\n", d, now(), what, name, cpu, y); fclose(f); }
}

static int allowed(const char *name) { // too soon after the last time?
    struct hist *h = NULL, *oldest = &H[0]; double t = now();
    for (int i = 0; i < 16; i++) { if (!strcmp(H[i].name, name)) h = &H[i]; if (H[i].at[0] < oldest->at[0]) oldest = &H[i]; }
    if (!h) { h = oldest; memset(h, 0, sizeof *h); snprintf(h->name, sizeof h->name, "%s", name); }
    double wait = h->at[4] && t - h->at[4] < 3600 ? PAUSE_LONG : PAUSE;
    if (h->at[0] && t - h->at[0] < wait) return 0;
    memmove(h->at + 1, h->at, 4 * sizeof(double)); h->at[0] = t;
    return 1;
}

/** Somebody signs in to Google or is in the store: a restart of the services would throw him out. Not longer than 5 minutes in a row. */
static int signing(const char *name) {
    static double since, asked; static int yes;
    if (strncmp(name, "com.google.", 11) && strncmp(name, "com.android.vending", 19)) return 0;
    double t = now();
    if (t - asked > 4) {
        char b[512]; int y = 0; FILE *f = popen("dumpsys window 2>/dev/null | grep mCurrentFocus", "re");
        while (f && fgets(b, sizeof b, f)) if (strstr(b, "com.google.android.gms/") || strstr(b, "com.google.android.gsf") || strstr(b, "com.android.vending/") || strstr(b, "setupwraith")) y = 1;
        if (f) pclose(f);
        if (y && (!yes || t - asked > 60)) since = t;
        yes = y; asked = t;
    }
    return yes && t - since < 300;
}

/** lmkd (ends programs when memory is short) can spin for ever; then Android waits for it, hangs and starts anew. init starts it again. */
static void memory_killer(double dt, long hz, int fresh, int dry) {
    static int pid, bad; static unsigned long long was; unsigned long long ut, st; char b[1024];
    if (!pid || slurp(pid, "comm", b, sizeof b) <= 0 || strncmp(b, "lmkd", 4)) {
        DIR *d = opendir("/proc"); struct dirent *e; pid = bad = was = 0;
        while (d && !pid && (e = readdir(d))) { int i = atoi(e->d_name); if (i && slurp(i, "comm", b, sizeof b) > 0 && !strcmp(b, "lmkd\n")) pid = i; }
        if (d) closedir(d);
        if (!pid) return;
    }
    if (slurp(pid, "stat", b, sizeof b) <= 0) return;
    char *q = strrchr(b, ')');
    if (!q || sscanf(q + 2, "%*c %*d %*d %*d %*d %*d %*u %*u %*u %*u %*u %llu %llu", &ut, &st) != 2) return;
    int cpu = fresh || !was ? 0 : (ut + st - was) * 100 / hz / dt; was = ut + st;
    bad = cpu > 80 ? bad + 1 : 0;
    if (bad < 2) return;
    note(dry ? "would end" : "ended", "lmkd", cpu, -1);
    if (!dry) kill(pid, SIGKILL);
    pid = bad = 0;
}

int main(int c, char **v) {
    int dry = c > 1 && !strcmp(v[1], "-n");
    double last = 0; long hz = sysconf(_SC_CLK_TCK);
    char b[1024], name[256], adj[16];
    for (;; sleep(STEP)) {
        double t = now(), dt = t - last; int fresh = last == 0 || dt > STEP * 3; // after sleep of the box the numbers mean nothing
        last = t;
        memory_killer(dt, hz, fresh, dry);
        DIR *d = opendir("/proc"); struct dirent *e; struct stat s;
        if (!d) continue;
        for (int i = 0; i < MAXP; i++) P[i].seen = 0;
        while ((e = readdir(d))) {
            int pid = atoi(e->d_name);
            if (!pid || fstatat(dirfd(d), e->d_name, &s, 0) || s.st_uid % 100000 < 10000) continue; // programs only
            if (slurp(pid, "stat", b, sizeof b) <= 0) continue;
            char *q = strrchr(b, ')'); unsigned long long ut, st, start;
            if (!q || sscanf(q + 2, "%*c %*d %*d %*d %*d %*d %*u %*u %*u %*u %*u %llu %llu %*d %*d %*d %*d %*d %*d %llu", &ut, &st, &start) != 3) continue;
            struct proc *p = NULL, *fr = NULL;
            for (int i = 0; i < MAXP && !p; i++) { if (P[i].pid == pid) p = &P[i]; else if (!P[i].pid && !fr) fr = &P[i]; }
            if (p && p->start != start) { p->pid = 0; fr = p; p = NULL; }
            if (!p) { if (fr) *fr = (struct proc){.pid = pid, .seen = 1, .ut = ut, .st = st, .start = start}; continue; }
            double du = ut - p->ut, ds = st - p->st; p->ut = ut; p->st = st; p->seen = 1;
            int cpu = fresh ? 0 : (du + ds) * 100 / hz / dt;
            if (cpu < CPU_MIN) { p->bad = p->spin = p->tid = 0; continue; }
            slurp(pid, "cmdline", name, sizeof name); slurp(pid, "oom_score_adj", adj, sizeof adj);
            if (!isdigit(adj[0]) || (atoi(adj) == 0 && strncmp(name, "com.google.android.gms", 22)) || !translated(pid)) { p->bad = p->spin = p->tid = 0; continue; }
            if (cpu < 85) p->tid = p->spin = 0;
            else if (spins(p) >= SPIN && !signing(name) && allowed(name)) { note(dry ? "would end" : "ended", name, cpu, -1); if (!dry) kill(pid, SIGKILL); p->spin = p->tid = 0; continue; }
            long y = yields(pid);
            if (y < YIELDS) { p->bad = 0; continue; }
            if (++p->bad == 1 && !dry) one_core(pid);
            if (p->bad < NEED) continue;
            if (signing(name) || !allowed(name)) continue;
            note(dry ? "would end" : "ended", name, cpu, y);
            if (dry) printf("%s cpu %d yields %ld adj %s", name, cpu, y, adj), fflush(stdout); else kill(pid, SIGKILL);
            p->bad = 0;
        }
        closedir(d);
        for (int i = 0; i < MAXP; i++) if (P[i].pid && !P[i].seen) P[i].pid = 0;
    }
}
