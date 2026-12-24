//go:build linux || android

package mobile

import "syscall"

func duplicateFileDescriptor(fd int) (int, error) {
	return syscall.Dup(fd)
}
