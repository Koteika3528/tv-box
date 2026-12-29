// irsend SCANCODE_HEX [count] [ms]: sends NEC frames through /dev/lirc0 (rc-loopback test)
#include <fcntl.h>
#include <linux/lirc.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <unistd.h>
int main(int c, char **v) {
    int fd = open("/dev/lirc0", O_RDWR), n = c > 2 ? atoi(v[2]) : 1;
    unsigned m = LIRC_MODE_SCANCODE;
    if (fd < 0 || ioctl(fd, LIRC_SET_SEND_MODE, &m)) { perror("lirc"); return 1; }
    while (n--) {
        struct lirc_scancode s;
        memset(&s, 0, sizeof s);
        s.scancode = strtoul(v[1], 0, 16);
        s.rc_proto = s.scancode > 0xffffff ? RC_PROTO_NEC32 : s.scancode > 0xffff ? RC_PROTO_NECX : RC_PROTO_NEC;
        if (write(fd, &s, sizeof s) != sizeof s) { perror("write"); return 1; }
        usleep((c > 3 ? atoi(v[3]) : 110) * 1000);
    }
    return 0;
}
