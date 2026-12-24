//go:build !linux && !android

package mobile

import "errors"

func duplicateFileDescriptor(fd int) (int, error) {
	return 0, errors.New("TUN file descriptor duplication requires Android")
}
