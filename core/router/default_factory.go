//go:build !with_singbox

package router

func newPlatformRuntime() RouterRuntime {
	return NewLightweightRuntime()
}

// HasRealSingBoxFactory reports whether a real sing-box v1.14.x backend factory
// is compiled and registered in this build. Always false without `-tags with_singbox`.
func HasRealSingBoxFactory() bool {
	return false
}
