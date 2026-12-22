// Old Wi-Fi counters in Android 9's traffic maps (CarLink, car screen). Every Wi-Fi off/on gives wlan0 a new interface number;
// the lines of the old numbers stay until a reboot and make NetworkStatsService slow.
//   tellinger list                 read only: lines per map and interface number
//   tellinger delete <n> [<n> ...] delete the lines of these interface numbers. Refused for a number that exists now,
//                                  or whose stored name is not wlan*/p2p*.
#include <errno.h>
#include <fcntl.h>
#include <net/if.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/syscall.h>
#include <unistd.h>
#include <linux/bpf.h>

struct stats_key { uint32_t uid, tag, set, ifindex; };
#define DIR_ "/sys/fs/bpf/traffic_"
#define MAXK 20000

static long bpf(int cmd, union bpf_attr *a) { return syscall(__NR_bpf, cmd, a, sizeof(*a)); }
static int open_map(const char *path, unsigned key, unsigned value) {
    union bpf_attr a; memset(&a, 0, sizeof a); a.pathname = (uint64_t)(uintptr_t)path;
    int fd = (int)bpf(BPF_OBJ_GET, &a);
    if (fd < 0) { printf("ERROR open %s: %s\n", path, strerror(errno)); exit(2); }
    // Never touch a map that does not look exactly as expected
    char p[64], line[128]; unsigned k = 0, v = 0; snprintf(p, sizeof p, "/proc/self/fdinfo/%d", fd);
    FILE *f = fopen(p, "r"); if (!f) { printf("ERROR fdinfo\n"); exit(2); }
    while (fgets(line, sizeof line, f)) { sscanf(line, "key_size: %u", &k); sscanf(line, "value_size: %u", &v); }
    fclose(f);
    if (k != key || v != value) { printf("ERROR %s: key %u value %u, expected %u %u\n", path, k, v, key, value); exit(3); }
    return fd;
}
static int next_key(int fd, const void *key, void *next) {
    union bpf_attr a; memset(&a, 0, sizeof a); a.map_fd = fd; a.key = (uint64_t)(uintptr_t)key; a.next_key = (uint64_t)(uintptr_t)next;
    return (int)bpf(BPF_MAP_GET_NEXT_KEY, &a);
}
static int lookup(int fd, const void *key, void *value) {
    union bpf_attr a; memset(&a, 0, sizeof a); a.map_fd = fd; a.key = (uint64_t)(uintptr_t)key; a.value = (uint64_t)(uintptr_t)value;
    return (int)bpf(BPF_MAP_LOOKUP_ELEM, &a);
}
static int del(int fd, const void *key) {
    union bpf_attr a; memset(&a, 0, sizeof a); a.map_fd = fd; a.key = (uint64_t)(uintptr_t)key;
    return (int)bpf(BPF_MAP_DELETE_ELEM, &a);
}
static int names;
static int name_of(uint32_t i, char *n) { memset(n, 0, IFNAMSIZ + 1); return lookup(names, &i, n); }
static int is_wifi(const char *n) { return !strncmp(n, "wlan", 4) || !strncmp(n, "p2p", 3); }

// All keys first, then work on them: deleting while walking a hash map can restart the walk
static int keys(int fd, unsigned size, unsigned char *out) {
    unsigned char cur[16]; memset(cur, 0xff, sizeof cur); int n = 0;   // 4.9: no NULL key; an unknown key gives the first one
    while (n < MAXK && next_key(fd, cur, out + n * size) == 0) { memcpy(cur, out + n * size, size); n++; }
    return n;
}
int main(int argc, char **argv) {
    int deleting = argc >= 3 && !strcmp(argv[1], "delete");
    if (!deleting && !(argc == 2 && !strcmp(argv[1], "list"))) { printf("use: list | delete <number> ...\n"); return 1; }
    names = open_map(DIR_ "iface_index_name_map", 4, IFNAMSIZ);
    struct { const char *path; unsigned key, value, at; } m[3] = {
        { DIR_ "uid_stats_map", 16, 32, 12 }, { DIR_ "tag_stats_map", 16, 32, 12 }, { DIR_ "iface_stats_map", 4, 32, 0 } };
    int fd[3]; for (int i = 0; i < 3; i++) fd[i] = open_map(m[i].path, m[i].key, m[i].value);
    uint32_t want[256]; int nw = 0;
    if (deleting) {
        if (argc - 2 > 256) { printf("too many\n"); return 1; }
        for (int i = 2; i < argc; i++) {
            char *end, now[IFNAMSIZ], n[IFNAMSIZ + 1]; unsigned long x = strtoul(argv[i], &end, 10);
            if (*end || !x || x > 1000000) { printf("not a number: %s\n", argv[i]); return 1; }
            if (if_indextoname((unsigned)x, now)) { printf("REFUSED %lu: in use now (%s)\n", x, now); return 4; }
            if (errno != ENXIO && errno != ENODEV) { printf("REFUSED %lu: cannot tell if it is in use (%s)\n", x, strerror(errno)); return 4; }
            if (name_of((uint32_t)x, n) || !is_wifi(n)) { printf("REFUSED %lu: not a known Wi-Fi number\n", x); return 4; }
            want[nw++] = (uint32_t)x;
        }
    }
    unsigned char *k = malloc(MAXK * 16); if (!k) return 5;
    for (int i = 0; i < 3; i++) {
        int n = keys(fd[i], m[i].key, k), done = 0, bad = 0;
        static uint32_t idx[4096]; static int cnt[4096]; int ni = 0;
        for (int j = 0; j < n; j++) {
            uint32_t x; memcpy(&x, k + j * m[i].key + m[i].at, 4);
            if (deleting) { for (int w = 0; w < nw; w++) if (want[w] == x) { if (del(fd[i], k + j * m[i].key)) bad++; else done++; } }
            else { int q = 0; while (q < ni && idx[q] != x) q++; if (q == ni) { if (ni == 4096) continue; idx[ni] = x; cnt[ni++] = 0; } cnt[q]++; }
        }
        printf("%s: %d lines", m[i].path + sizeof(DIR_) - 1, n);
        if (deleting) printf(", deleted %d, failed %d", done, bad);
        printf("\n");
        if (!deleting) for (int q = 0; q < ni; q++) { char a[IFNAMSIZ + 1], b[IFNAMSIZ]; if (name_of(idx[q], a)) strcpy(a, "?");
            printf("  %u %s %d %s\n", idx[q], a, cnt[q], if_indextoname(idx[q], b) ? "in-use" : is_wifi(a) ? "old" : "other"); }
    }
    return 0;
}
