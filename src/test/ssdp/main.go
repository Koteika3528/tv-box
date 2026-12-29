// ssdp: asks the network like the YouTube app on a phone does, prints who answers
package main

import (
	"fmt"
	"net"
	"time"
)

func main() {
	c, err := net.ListenUDP("udp4", nil)
	if err != nil {
		panic(err)
	}
	c.WriteToUDP([]byte("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 1\r\nST: urn:dial-multiscreen-org:service:dial:1\r\n\r\n"), &net.UDPAddr{IP: net.IPv4(239, 255, 255, 250), Port: 1900})
	c.SetDeadline(time.Now().Add(3 * time.Second))
	b := make([]byte, 2000)
	for {
		n, a, err := c.ReadFromUDP(b)
		if err != nil {
			return
		}
		fmt.Printf("%s\n%s", a, b[:n])
	}
}
