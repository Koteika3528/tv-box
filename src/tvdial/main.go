// tvdial: shows the box to the YouTube app on phones in the home network ("Watch on TV"), without any account.
// DIAL is an open protocol (dial-multiscreen.org): the phone asks the network over SSDP, we answer with the name of the box,
// the phone asks for the state of the app "YouTube" and starts it with a pairing code; the rest goes between the phone, YouTube and its app.
// Answers only to private addresses of the same network. Google Cast is another thing and is not imitated here.
package main

import (
	"bufio"
	"bytes"
	"encoding/xml"
	"fmt"
	"io"
	"log"
	"net"
	"net/http"
	"net/url"
	"os"
	"os/exec"
	"strings"
	"sync"
	"syscall"
	"time"
)

const (
	port = 8060
	st   = "urn:dial-multiscreen-org:service:dial:1"
	yt   = "com.google.android.youtube.tv"
)

var (
	mu    sync.Mutex
	extra = url.Values{} // what the app told about itself, for the phones
)

func one(f string) string { b, _ := os.ReadFile(f); return strings.TrimSpace(string(b)) }
func id() string {
	s := one("/data/tv/id")
	if len(s) != 32 {
		return ""
	}
	return s[:8] + "-" + s[8:12] + "-" + s[12:16] + "-" + s[16:20] + "-" + s[20:]
}
func name() string {
	if s := one("/data/tv/name"); s != "" {
		return s
	}
	return "ТВ-приставка"
}
func esc(s string) string { var b bytes.Buffer; xml.EscapeText(&b, []byte(s)); return b.String() }

// home: our address in the network the asker is in; nil for strangers
func home(ip net.IP) net.IP {
	if ip4 := ip.To4(); ip4 != nil && ip4.IsPrivate() {
		as, _ := net.InterfaceAddrs()
		for _, a := range as {
			if n, ok := a.(*net.IPNet); ok && n.IP.To4() != nil && n.Contains(ip4) {
				return n.IP.To4()
			}
		}
	}
	return nil
}

func sh(a ...string) string { b, _ := exec.Command("/system/bin/cmd", a...).Output(); return string(b) }
func installed() bool       { return strings.Contains(sh("package", "path", yt), "package:") }
func running() bool {
	b, _ := exec.Command("/system/bin/pidof", yt).Output()
	return len(bytes.TrimSpace(b)) > 0
}

func search(i net.Interface, c *net.UDPConn) {
	b := make([]byte, 2048)
	for {
		n, from, err := c.ReadFromUDP(b)
		if err != nil {
			return
		}
		me := home(from.IP)
		if me == nil || !bytes.HasPrefix(b[:n], []byte("M-SEARCH")) {
			continue
		}
		r, err := http.ReadRequest(bufio.NewReader(bytes.NewReader(append(b[:n:n], "\r\n"...))))
		if err != nil {
			continue
		}
		if t := r.Header.Get("ST"); t != st && t != "ssdp:all" || id() == "" || !installed() {
			continue
		}
		fmt.Fprintf(sender{c, from}, "HTTP/1.1 200 OK\r\nCACHE-CONTROL: max-age=1800\r\nEXT:\r\nLOCATION: http://%s:%d/dd.xml\r\nSERVER: Linux/6 UPnP/1.1 KotikTV/1\r\nST: %s\r\nUSN: uuid:%s::%s\r\nBOOTID.UPNP.ORG: 1\r\n\r\n", me, port, st, id(), st)
	}
}

type sender struct {
	c  *net.UDPConn
	to *net.UDPAddr
}

func (s sender) Write(b []byte) (int, error) { return s.c.WriteToUDP(b, s.to) }

func listen() { // networks come and go: a look every 10 s
	on := map[string]*net.UDPConn{}
	for ; ; time.Sleep(10 * time.Second) {
		is, _ := net.Interfaces()
		now := map[string]bool{}
		for _, i := range is {
			as, _ := i.Addrs()
			for _, a := range as {
				n, ok := a.(*net.IPNet)
				if !ok || n.IP.To4() == nil || !n.IP.IsPrivate() || i.Flags&net.FlagUp == 0 || i.Flags&net.FlagMulticast == 0 || i.Flags&net.FlagPointToPoint != 0 {
					continue
				}
				k := i.Name + n.String()
				now[k] = true
				if on[k] != nil {
					continue
				}
				c, err := net.ListenMulticastUDP("udp4", &i, &net.UDPAddr{IP: net.IPv4(239, 255, 255, 250), Port: 1900})
				if err != nil {
					log.Print(i.Name, " ", err)
					continue
				}
				if r, err := c.SyscallConn(); err == nil { // the answer goes to the home network also while a VPN is on
					r.Control(func(fd uintptr) { syscall.SetsockoptString(int(fd), syscall.SOL_SOCKET, syscall.SO_BINDTODEVICE, i.Name) })
				}
				on[k] = c
				go search(i, c)
			}
		}
		for k, c := range on {
			if !now[k] {
				c.Close()
				delete(on, k)
			}
		}
	}
}

func answer(w http.ResponseWriter, r *http.Request) {
	h, _, _ := net.SplitHostPort(r.RemoteAddr)
	ip := net.ParseIP(h)
	own := ip != nil && ip.IsLoopback()
	me := home(ip)
	if me == nil && !own {
		w.WriteHeader(403)
		return
	}
	if o := r.Header.Get("Origin"); o != "" && !strings.HasPrefix(o, "package:") && o != "https://www.youtube.com" { // pages of strangers in a browser at home
		w.WriteHeader(403)
		return
	}
	w.Header().Set("Content-Type", "text/xml; charset=utf-8")
	switch p := strings.TrimSuffix(r.URL.Path, "/"); {
	case p == "/dd.xml" && r.Method == "GET":
		w.Header().Set("Application-URL", fmt.Sprintf("http://%s:%d/apps/", me, port))
		fmt.Fprintf(w, "<?xml version=\"1.0\"?>\n<root xmlns=\"urn:schemas-upnp-org:device-1-0\"><specVersion><major>1</major><minor>0</minor></specVersion><device><deviceType>urn:schemas-upnp-org:device:tvdevice:1</deviceType><friendlyName>%s</friendlyName><manufacturer>Kotik</manufacturer><modelName>Kotik TV</modelName><UDN>uuid:%s</UDN></device></root>\n", esc(name()), id())
	case p == "/apps/YouTube" && !installed():
		w.WriteHeader(404)
	case p == "/apps/YouTube" && r.Method == "GET":
		s, more := "stopped", ""
		if running() {
			s = "running"
			mu.Lock()
			for k, v := range extra {
				more += "<" + k + ">" + esc(v[0]) + "</" + k + ">"
			}
			mu.Unlock()
		}
		fmt.Fprintf(w, "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<service xmlns=\"urn:dial-multiscreen-org:schemas:dial\" dialVer=\"2.1\"><name>YouTube</name><options allowStop=\"false\"/><state>%s</state>%s<additionalData>%s</additionalData></service>\n", s, map[bool]string{true: "<link rel=\"run\" href=\"run\"/>"}[s == "running"], more)
	case p == "/apps/YouTube" && r.Method == "POST":
		b, _ := io.ReadAll(io.LimitReader(r.Body, 4097))
		q, err := url.ParseQuery(string(b))
		if err != nil || len(b) > 4096 {
			w.WriteHeader(400)
			return
		}
		q.Set("additionalDataUrl", fmt.Sprintf("http://localhost:%d/apps/YouTube/dial_data", port))
		u := "https://www.youtube.com/tv?launch=dial&" + q.Encode()
		exec.Command("/system/bin/input", "keyevent", "224").Run() // the box may sleep
		out := sh("activity", "start-activity", "-a", "android.intent.action.VIEW", "-d", u, "-p", yt)
		if strings.Contains(out, "Error") {
			log.Print("not started: ", out)
			w.WriteHeader(503)
			return
		}
		w.Header().Set("LOCATION", fmt.Sprintf("http://%s:%d/apps/YouTube/run", me, port))
		w.WriteHeader(201)
	case p == "/apps/YouTube/dial_data" && r.Method == "POST" && own:
		b, _ := io.ReadAll(io.LimitReader(r.Body, 4096))
		if q, err := url.ParseQuery(string(b)); err == nil {
			mu.Lock()
			extra = url.Values{}
			for k, v := range q {
				if strings.Trim(k, "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_") == "" && k != "" {
					extra[k] = v
				}
			}
			mu.Unlock()
		}
	default:
		w.WriteHeader(404)
	}
}

func main() {
	log.SetFlags(0)
	go listen()
	s := &http.Server{Addr: fmt.Sprintf(":%d", port), Handler: http.HandlerFunc(answer), ReadTimeout: 10 * time.Second, WriteTimeout: 20 * time.Second, IdleTimeout: 30 * time.Second, MaxHeaderBytes: 16 << 10}
	for {
		log.Print(s.ListenAndServe())
		time.Sleep(5 * time.Second)
	}
}
