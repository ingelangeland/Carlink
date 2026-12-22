// Old Wi-Fi counters in Android 9's traffic maps (CarLink, car screen). Every Wi-Fi off/on gives wlan0 a new interface number;
// the lines of the old numbers stay until a reboot and make NetworkStatsService slow.
//   tellinger list                 read only: lines per map and interface number
//   tellinger clean                delete the lines of every Wi-Fi number (stored name wlan*/p2p*) that no longer exists.
//                                  A number that exists, has another name, or cannot be checked is kept.
// Numbers are never reused before a reboot, and each one is checked after its lines were read: a new connection is always kept.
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
// Is this interface gone for certain? Any doubt means no.
static int gone(uint32_t i) {
    char now[IFNAMSIZ]; errno = 0;
    return i && !if_indextoname(i, now) && (errno == ENXIO || errno == ENODEV);
}
int main(int argc, char **argv) {
    int clean = argc == 2 && !strcmp(argv[1], "clean");
    if (!clean && !(argc == 2 && !strcmp(argv[1], "list"))) { printf("use: list | clean\n"); return 1; }
    names = open_map(DIR_ "iface_index_name_map", 4, IFNAMSIZ);
    struct { const char *path; unsigned key, value, at; } m[3] = {
        { DIR_ "uid_stats_map", 16, 32, 12 }, { DIR_ "tag_stats_map", 16, 32, 12 }, { DIR_ "iface_stats_map", 4, 32, 0 } };
    // All maps are opened and checked before anything is deleted
    int fd[3]; for (int i = 0; i < 3; i++) fd[i] = open_map(m[i].path, m[i].key, m[i].value);
    unsigned char *k = malloc(MAXK * 16); if (!k) { printf("ERROR memory\n"); return 5; }
    static uint32_t idx[4096]; static int cnt[4096], old[4096]; int ni = 0, removed = 0, kept = 0, failed = 0;
    for (int i = 0; i < 3; i++) {
        int n = keys(fd[i], m[i].key, k);
        for (int j = 0; j < n; j++) {
            uint32_t x; memcpy(&x, k + j * m[i].key + m[i].at, 4);
            int q = 0; while (q < ni && idx[q] != x) q++;
            if (q == ni) {
                if (ni == 4096) { kept++; continue; }
                char a[IFNAMSIZ + 1]; idx[ni] = x; cnt[ni] = 0; old[ni++] = name_of(x, a) == 0 && is_wifi(a) && gone(x);
            }
            cnt[q]++;
            if (!clean || !old[q]) kept++;
            else if (del(fd[i], k + j * m[i].key) == 0) removed++;
            else if (errno != ENOENT) failed++;
        }
    }
    int numbers = 0;
    for (int q = 0; q < ni; q++) {
        if (old[q]) numbers++;
        if (!clean) { char a[IFNAMSIZ + 1]; if (name_of(idx[q], a)) strcpy(a, "?"); printf("%u %s %d %s\n", idx[q], a, cnt[q], old[q] ? "old" : "keep"); }
    }
    printf("%s removed=%d numbers=%d kept=%d failed=%d\n", clean ? "CLEANED" : "LISTED", removed, numbers, kept, failed);
    return 0;
}
