// Bare til emulatoren i laboratoriet: «su» for CarLink. «bro d» = tjener (startes som root), ellers klient: standard inn → sh → standard ut.
#include <arpa/inet.h>
#include <fcntl.h>
#include <poll.h>
#include <signal.h>
#include <string.h>
#include <sys/socket.h>
#include <unistd.h>
static int all(int f, const char *b, ssize_t n) { while (n > 0) { ssize_t w = write(f, b, n); if (w <= 0) return -1; b += w; n -= w; } return 0; }
int main(int c, char **v) {
  struct sockaddr_in a; memset(&a, 0, sizeof a); a.sin_family = AF_INET; a.sin_port = htons(7999); a.sin_addr.s_addr = htonl(INADDR_LOOPBACK);
  int s = socket(AF_INET, SOCK_STREAM, 0), one = 1;
  if (c > 1 && !strcmp(v[1], "d")) {
    setsockopt(s, SOL_SOCKET, SO_REUSEADDR, &one, sizeof one); if (bind(s, (void *)&a, sizeof a) || listen(s, 32)) return 2;
    if (fork()) return 0;
    setsid(); signal(SIGCHLD, SIG_IGN); { int n = open("/dev/null", O_RDWR); dup2(n, 0); dup2(n, 1); dup2(n, 2); }   // ellers venter adb på tjeneren
    for (;;) { int k = accept(s, 0, 0); if (k < 0) continue;
      if (!fork()) { signal(SIGCHLD, SIG_DFL); close(s); dup2(k, 0); dup2(k, 1); dup2(k, 2); if (k > 2) close(k); execl("/system/bin/sh", "sh", (char *)0); _exit(3); }
      close(k); }
  }
  signal(SIGPIPE, SIG_IGN); if (connect(s, (void *)&a, sizeof a)) return 1;
  struct pollfd p[2] = {{0, POLLIN, 0}, {s, POLLIN, 0}}; char b[8192];
  for (;;) { if (poll(p, 2, -1) < 0) return 1;
    if (p[1].revents) { ssize_t n = read(s, b, sizeof b); if (n <= 0) return 0; if (all(1, b, n)) return 0; }
    if (p[0].fd >= 0 && p[0].revents) { ssize_t n = read(0, b, sizeof b); if (n <= 0) { shutdown(s, SHUT_WR); p[0].fd = -1; } else if (all(s, b, n)) p[0].fd = -1; } }
}
