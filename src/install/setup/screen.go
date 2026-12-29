package main

import (
	"image"
	"image/color"
	"image/draw"
	"os"
	"syscall"
	"time"
	"unsafe"

	"golang.org/x/image/font"
	"golang.org/x/image/font/gofont/gobold"
	"golang.org/x/image/font/gofont/goregular"
	"golang.org/x/image/font/opentype"
	"golang.org/x/image/math/fixed"
)

// screen draws on the plain framebuffer that UEFI leaves behind: no X, no graphics driver needed.
type screen struct {
	mem          []byte
	w, h, line   int
	bpp          int
	rOff, bOff   int
	img          *image.RGBA
	big, mid, sm font.Face
	k            float64
}

var white, black, grey, dark = color.RGBA{255, 255, 255, 255}, color.RGBA{0, 0, 0, 255}, color.RGBA{166, 166, 173, 255}, color.RGBA{44, 44, 48, 255}

func openScreen() (*screen, error) {
	f, err := os.OpenFile("/dev/fb0", os.O_RDWR, 0)
	if err != nil {
		return nil, err
	}
	var v [40]uint32 // fb_var_screeninfo
	if _, _, e := syscall.Syscall(syscall.SYS_IOCTL, f.Fd(), 0x4600, uintptr(unsafe.Pointer(&v))); e != 0 {
		return nil, e
	}
	var x [80]byte // fb_fix_screeninfo
	if _, _, e := syscall.Syscall(syscall.SYS_IOCTL, f.Fd(), 0x4602, uintptr(unsafe.Pointer(&x))); e != 0 {
		return nil, e
	}
	s := &screen{w: int(v[0]), h: int(v[1]), bpp: int(v[6]) / 8, rOff: int(v[8]) / 8, bOff: int(v[14]) / 8}
	s.line = int(*(*uint32)(unsafe.Pointer(&x[48])))
	if s.mem, err = syscall.Mmap(int(f.Fd()), 0, s.line*s.h, syscall.PROT_READ|syscall.PROT_WRITE, syscall.MAP_SHARED); err != nil {
		return nil, err
	}
	if t, err := os.OpenFile("/dev/tty0", os.O_RDWR, 0); err == nil {
		syscall.Syscall(syscall.SYS_IOCTL, t.Fd(), 0x4B3A, 1) // KD_GRAPHICS: the console must not draw over us
	}
	s.img = image.NewRGBA(image.Rect(0, 0, s.w, s.h))
	s.k = float64(s.h) / 1080
	face := func(b []byte, size float64) font.Face {
		f, _ := opentype.Parse(b)
		r, _ := opentype.NewFace(f, &opentype.FaceOptions{Size: size * s.k, DPI: 72, Hinting: font.HintingFull})
		return r
	}
	s.big, s.mid, s.sm = face(gobold.TTF, 64), face(gobold.TTF, 32), face(goregular.TTF, 32)
	return s, nil
}

func (s *screen) px(v int) int { return int(float64(v) * s.k) }

func (s *screen) clear() { draw.Draw(s.img, s.img.Bounds(), image.Black, image.Point{}, draw.Src) }

func (s *screen) text(f font.Face, c color.Color, t string, cx, y int) {
	d := font.Drawer{Dst: s.img, Src: image.NewUniform(c), Face: f}
	d.Dot = fixed.P(cx-d.MeasureString(t).Ceil()/2, y)
	d.DrawString(t)
}

func (s *screen) width(f font.Face, t string) int { return font.MeasureString(f, t).Ceil() }

func (s *screen) box(x, y, w, h, r int, c color.RGBA) { // rounded rectangle
	for j := 0; j < h; j++ {
		for i := 0; i < w; i++ {
			dx, dy := 0, 0
			if i < r {
				dx = r - i
			} else if i >= w-r {
				dx = i - (w - r - 1)
			}
			if j < r {
				dy = r - j
			} else if j >= h-r {
				dy = j - (h - r - 1)
			}
			if dx*dx+dy*dy <= r*r {
				s.img.SetRGBA(x+i, y+j, c)
			}
		}
	}
}

func (s *screen) show() {
	for y := 0; y < s.h; y++ {
		src, dst := s.img.Pix[y*s.img.Stride:], s.mem[y*s.line:]
		if s.bpp == 4 {
			for x := 0; x < s.w; x++ {
				dst[x*4+s.rOff], dst[x*4+1], dst[x*4+s.bOff], dst[x*4+3] = src[x*4], src[x*4+1], src[x*4+2], 255
			}
		} else if s.bpp == 2 {
			for x := 0; x < s.w; x++ {
				p := uint16(src[x*4]>>3)<<11 | uint16(src[x*4+1]>>2)<<5 | uint16(src[x*4+2]>>3)
				dst[x*2], dst[x*2+1] = byte(p), byte(p>>8)
			}
		}
	}
}

// keys reads every input device, also ones plugged in later.
func keys() <-chan uint16 {
	ch := make(chan uint16, 8)
	go func() {
		seen := map[string]bool{}
		for {
			l, _ := os.ReadDir("/dev/input")
			for _, e := range l {
				p := "/dev/input/" + e.Name()
				if seen[p] || len(e.Name()) < 6 || e.Name()[:5] != "event" {
					continue
				}
				seen[p] = true
				go func() {
					defer func() { delete(seen, p) }()
					f, err := os.Open(p)
					if err != nil {
						return
					}
					defer f.Close()
					var b [24]byte
					for {
						if n, err := f.Read(b[:]); err != nil || n != 24 {
							return
						}
						if b[16] == 1 && b[20] == 1 { // EV_KEY, pressed
							ch <- uint16(b[18]) | uint16(b[19])<<8
						}
					}
				}()
			}
			time.Sleep(time.Second)
		}
	}()
	return ch
}
