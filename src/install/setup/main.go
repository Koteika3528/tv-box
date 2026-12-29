// Installer of the TV box system. Three steps: choose the disk, confirm, take the USB stick out.
package main

import (
	"bytes"
	"crypto/sha256"
	"encoding/hex"
	"errors"
	"fmt"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"strconv"
	"strings"
	"syscall"
	"time"
)

const (
	src  = "/src"  // USB stick
	sysd = "/simg" // system.efs opened: system.img
	need = 32 << 30
)

type disk struct {
	dev, name string
	size      int64
}

var (
	scr *screen
	kb  <-chan uint16
	log bytes.Buffer
)

func read(p string) string { b, _ := os.ReadFile(p); return strings.TrimSpace(string(b)) }

// disks lists fixed disks; the stick we started from never gets in.
func disks() (l []disk) {
	from := read("/run/srcdev")
	e, _ := os.ReadDir("/sys/block")
	for _, d := range e {
		n := d.Name()
		if strings.HasPrefix(n, "loop") || strings.HasPrefix(n, "ram") || strings.HasPrefix(n, "sr") || strings.HasPrefix(n, "zram") || strings.HasPrefix(n, "dm-") ||
			strings.Contains(n, "boot") || n == from || read("/sys/block/"+n+"/removable") == "1" || read("/sys/block/"+n+"/ro") == "1" {
			continue
		}
		if t, _ := filepath.EvalSymlinks("/sys/block/" + n); strings.Contains(t, "/usb") {
			continue
		}
		s, _ := strconv.ParseInt(read("/sys/block/"+n+"/size"), 10, 64)
		if s*512 < need {
			continue
		}
		name := read("/sys/block/" + n + "/device/model")
		if name == "" {
			name = n
		}
		l = append(l, disk{"/dev/" + n, name, s * 512})
	}
	return
}

func (d disk) String() string { return fmt.Sprintf(T("%s, %d ГБ", "%s, %d GB"), d.name, (d.size+5e8)/1e9) }

var russian bool

// T picks the language chosen on the first page.
func T(ru, en string) string {
	if russian {
		return ru
	}
	return en
}

// page draws a heading, lines and buttons; ask waits for the choice.
func page(title string, lines []string, buttons []string, sel int, progress int) {
	s := scr
	s.clear()
	cx, y := s.w/2, s.px(400)
	s.text(s.big, white, title, cx, y)
	y += s.px(80)
	for _, t := range lines {
		s.text(s.sm, grey, t, cx, y)
		y += s.px(48)
	}
	if progress >= 0 {
		w, h := s.px(900), s.px(12)
		s.box(cx-w/2, y, w, h, h/2, dark)
		if p := w * progress / 100; p > h {
			s.box(cx-w/2, y, p, h, h/2, white)
		}
		s.text(s.mid, white, fmt.Sprintf("%d%%", progress), cx, y+s.px(80))
	}
	if len(buttons) > 0 {
		pad, gap, h := s.px(48), s.px(28), s.px(88)
		total := -gap
		for _, b := range buttons {
			total += s.width(s.mid, b) + 2*pad + gap
		}
		x := cx - total/2
		y += s.px(30)
		for i, b := range buttons {
			w := s.width(s.mid, b) + 2*pad
			bg, fg := dark, white
			if i == sel {
				bg, fg = white, black
			}
			s.box(x, y, w, h, h/2, bg)
			s.text(s.mid, fg, b, x+w/2, y+h/2+s.px(11))
			x += w + gap
		}
		s.text(s.sm, dark, T("Стрелки и Enter", "Arrows and Enter"), cx, s.h-s.px(60))
	}
	s.show()
}

func ask(title string, lines, buttons []string, sel int) int {
	for {
		page(title, lines, buttons, sel, -1)
		switch <-kb {
		case 105, 103:
			sel = (sel + len(buttons) - 1) % len(buttons)
		case 106, 108, 15:
			sel = (sel + 1) % len(buttons)
		case 28, 96, 352, 353:
			return sel
		}
	}
}

func run(name string, a ...string) error {
	fmt.Fprintln(&log, "$", name, strings.Join(a, " "))
	c := exec.Command(name, a...)
	c.Stdout, c.Stderr = &log, &log
	if err := c.Run(); err != nil {
		return fmt.Errorf("%s: %w", name, err)
	}
	return nil
}

func power(cmd int) {
	syscall.Sync()
	syscall.Reboot(cmd)
	select {}
}

func copyFile(from, to string) error {
	i, err := os.Open(from)
	if err != nil {
		return err
	}
	defer i.Close()
	o, err := os.Create(to)
	if err != nil {
		return err
	}
	if _, err = io.Copy(o, i); err == nil {
		err = o.Sync()
	}
	return errors.Join(err, o.Close())
}

func sum(p string, size int64, tell func(int64)) (string, error) {
	f, err := os.Open(p)
	if err != nil {
		return "", err
	}
	defer f.Close()
	h, b, n := sha256.New(), make([]byte, 4<<20), int64(0)
	for {
		k, err := f.Read(b)
		h.Write(b[:k])
		n += int64(k)
		tell(n)
		if err == io.EOF {
			break
		}
		if err != nil {
			return "", err
		}
	}
	if n != size {
		return "", fmt.Errorf(T("прочитано %d из %d", "read %d of %d"), n, size)
	}
	return hex.EncodeToString(h.Sum(nil)), nil
}

func install(d disk) error {
	last := -1
	step := func(t string, p int) {
		if p != last {
			last = p
			page(T("Устанавливаю", "Installing"), []string{t}, nil, 0, p)
		}
	}
	step(T("Готовлю диск", "Preparing the disk"), 1)
	run("umount", "-a", "-t", "ext4,vfat")
	if err := run("wipefs", "-af", d.dev); err != nil {
		return err
	}
	c := exec.Command("sfdisk", "--wipe", "always", "--wipe-partitions", "always", "-q", d.dev)
	c.Stdin = strings.NewReader("label: gpt\nsize=512MiB, type=U, name=TVBOOT\nsize=18GiB, type=L, name=TVSYS\ntype=L, name=TVDATA\n")
	c.Stdout, c.Stderr = &log, &log
	if err := c.Run(); err != nil {
		return fmt.Errorf("sfdisk: %w", err)
	}
	p := d.dev
	if strings.ContainsAny(p[len(p)-1:], "0123456789") {
		p += "p"
	}
	for i := 0; i < 100; i++ {
		if _, err := os.Stat(p + "3"); err == nil {
			break
		}
		time.Sleep(100 * time.Millisecond)
	}
	step(T("Готовлю диск", "Preparing the disk"), 3)
	for _, a := range [][]string{
		{"mkfs.vfat", "-F", "32", "-n", "TVBOOT", p + "1"},
		{"mkfs.ext4", "-qF", "-m", "0", "-L", "TVSYS", p + "2"},
		{"mkfs.ext4", "-qF", "-m", "1", "-O", "^metadata_csum_seed,^orphan_file", "-L", "TVDATA", p + "3"},
		{"mount", "-t", "vfat", p + "1", "/esp"},
		{"mount", "-t", "ext4", p + "2", "/dst"},
	} {
		if err := run(a[0], a[1:]...); err != nil {
			return err
		}
	}
	step(T("Копирую систему", "Copying the system"), 5)
	want := strings.Fields(read(src + "/system.sha256"))
	st, err := os.Stat(sysd + "/system.img")
	if err != nil || len(want) == 0 {
		return errors.New(T("на флешке нет системы, запиши её заново", "there is no system on the stick, write it again"))
	}
	size := st.Size()
	i, err := os.Open(sysd + "/system.img")
	if err != nil {
		return err
	}
	o, err := os.Create("/dst/system_a.img")
	if err != nil {
		return err
	}
	b, n, h := make([]byte, 4<<20), int64(0), sha256.New()
	for {
		k, err := i.Read(b)
		if k > 0 {
			h.Write(b[:k])
			if _, e := o.Write(b[:k]); e != nil {
				return fmt.Errorf(T("запись на диск: %w", "writing to the disk: %w"), e)
			}
			if n += int64(k); n%(256<<20) == 0 {
				o.Sync() // keeps the bar honest
			}
			step(T("Копирую систему", "Copying the system"), 5+int(n*65/size))
		}
		if err == io.EOF {
			break
		}
		if err != nil {
			return fmt.Errorf(T("чтение флешки: %w", "reading the stick: %w"), err)
		}
	}
	if err := errors.Join(o.Sync(), o.Close()); err != nil {
		return err
	}
	if hex.EncodeToString(h.Sum(nil)) != want[0] {
		return errors.New(T("файл системы на флешке повреждён, запиши флешку заново", "the system file on the stick is damaged, write the stick again"))
	}
	os.WriteFile("/proc/sys/vm/drop_caches", []byte("3"), 0)
	got, err := sum("/dst/system_a.img", size, func(n int64) { step(T("Проверяю записанное", "Checking what was written"), 70+int(n*25/size)) })
	if err != nil {
		return err
	}
	if got != want[0] {
		return errors.New(T("диск записал не то, что ему дали: похоже, он неисправен", "the disk did not store what it was given, it looks faulty"))
	}
	step(T("Ставлю загрузчик", "Installing the boot loader"), 96)
	for _, m := range []string{"/esp/EFI/BOOT", "/esp/EFI/tv", "/dst/boot/grub"} {
		if err := os.MkdirAll(m, 0755); err != nil {
			return err
		}
	}
	for _, f := range [][2]string{
		{"/tv/kernel", "/dst/kernel_a"}, {"/tv/kernel", "/dst/kernel_b"}, {"/tv/initrd.img", "/dst/initrd_a.img"}, {"/tv/initrd.img", "/dst/initrd_b.img"},
		{"/tv/recovery.img", "/dst/recovery_a.img"}, {"/tv/recovery.img", "/dst/recovery_b.img"},
		{"/tv/grubx64.efi", "/esp/EFI/BOOT/BOOTX64.EFI"}, {"/tv/grubx64.efi", "/esp/EFI/tv/grubx64.efi"}, {"/tv/grub.cfg", "/esp/EFI/tv/grub.cfg"},
	} {
		if err := copyFile(src+f[0], f[1]); err != nil {
			return err
		}
	}
	env := []byte("# GRUB Environment Block\nslot=_a\ntries=ok\n")
	env = append(env, bytes.Repeat([]byte("#"), 1024-len(env))...)
	fstab := "$FS/system$SLOT.img system$SLOT\n$FS/kernel$SLOT kernel$SLOT\n$FS/initrd$SLOT.img initrd$SLOT\n$FS/recovery$SLOT.img recovery$SLOT\n$FS/misc.img misc\n" +
		"LABEL=TVDATA userdata ext4 noatime defaults\n$FS/boot bootloader\nnone /sys/firmware/efi/efivars efivarfs defaults defaults\n"
	if err := errors.Join(os.WriteFile("/esp/EFI/tv/grubenv", env, 0644), os.WriteFile("/dst/fstab.android", []byte(fstab), 0644),
		os.WriteFile("/dst/boot/grub/android.cfg", []byte("SLOT=_a\nCMDLINE=\nMODE=normal\n"), 0644), os.WriteFile("/dst/misc.img", make([]byte, 4<<20), 0644)); err != nil {
		return err
	}
	if x := read(src + "/tv/extra.cfg"); x != "" { // test builds only
		os.WriteFile("/esp/EFI/tv/extra.cfg", []byte(x+"\n"), 0644)
	}
	syscall.Sync()
	if err := errors.Join(run("umount", "/esp"), run("umount", "/dst")); err != nil {
		return err
	}
	run("efibootmgr", "-q", "-c", "-d", d.dev, "-p", "1", "-L", "TV", "-l", "\\EFI\\tv\\grubx64.efi") // the default path works without it
	step(T("Готово", "Done"), 100)
	return nil
}

func fail(err error) {
	fmt.Fprintln(&log, "ERROR", err)
	run("dmesg")
	run("mount", "-o", "remount,rw", src)
	note := T("Подробности записать не удалось.", "Could not save the details.")
	if os.WriteFile(src+"/install-log.txt", log.Bytes(), 0644) == nil {
		note = T("Подробности на флешке, файл install-log.txt.", "Details are on the stick, in install-log.txt.")
	}
	fmt.Println(log.String())
	if ask(T("Не получилось", "That did not work"), []string{err.Error(), note}, []string{T("Попробовать ещё раз", "Try again"), T("Выключить", "Turn off")}, 0) == 1 {
		power(syscall.LINUX_REBOOT_CMD_POWER_OFF)
	}
}

func main() {
	var err error
	for i := 0; i < 50; i++ {
		if scr, err = openScreen(); err == nil {
			break
		}
		time.Sleep(200 * time.Millisecond)
	}
	if err != nil {
		fmt.Println("screen:", err)
		return
	}
	kb = keys()
	russian = ask("TV setup", []string{"Language / Язык"}, []string{"English", "Русский"}, 0) == 1
	if e := read("/run/error"); e != "" {
		for {
			fail(errors.New(e))
			power(syscall.LINUX_REBOOT_CMD_RESTART)
		}
	}
	for {
		l := disks()
		if len(l) == 0 {
			if ask(T("Диск не найден", "No disk found"), []string{T("Нужен внутренний диск от 32 ГБ. Проверь, подключён ли он.", "An internal disk of 32 GB or more is needed. Check that it is connected.")}, []string{T("Искать ещё раз", "Search again"), T("Выключить", "Turn off")}, 0) == 1 {
				power(syscall.LINUX_REBOOT_CMD_POWER_OFF)
			}
			continue
		}
		d := l[0]
		if len(l) > 1 {
			var b []string
			for _, x := range l {
				b = append(b, x.String())
			}
			d = l[ask(T("Куда установить?", "Where to install?"), []string{T("Диск будет стёрт полностью", "The disk will be erased completely")}, b, 0)]
		} else if ask(T("Установка ТВ", "TV setup"), []string{T("Система встанет на диск ", "The system goes to ") + d.String()}, []string{T("Установить", "Install"), T("Выключить", "Turn off")}, 0) == 1 {
			power(syscall.LINUX_REBOOT_CMD_POWER_OFF)
		}
		if ask(T("Стереть диск?", "Erase the disk?"), []string{d.String(), T("Всё, что на нём есть, пропадёт безвозвратно", "Everything on it will be lost for good")}, []string{T("Отмена", "Cancel"), T("Стереть и установить", "Erase and install")}, 0) == 0 {
			continue
		}
		if err := install(d); err != nil {
			run("umount", "/esp")
			run("umount", "/dst")
			fail(err)
			continue
		}
		ask(T("Готово", "Done"), []string{T("Вынь флешку и нажми Enter", "Remove the stick and press Enter"), T("Первый запуск займёт пару минут", "The first start takes a couple of minutes")}, []string{T("Перезагрузить", "Restart")}, 0)
		power(syscall.LINUX_REBOOT_CMD_RESTART)
	}
}
