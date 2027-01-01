//go:build !with_singbox

package router

func newPlatformRuntime() RouterRuntime {
	return NewLightweightRuntime()
}
