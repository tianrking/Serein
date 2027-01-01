.PHONY: help bootstrap test-core test-android android-debug android-release-apk android-aab release-bundle verify-16kb verify-core-aar build-core-aar build-engines

JAVA_HOME_17 := $(shell [ -d /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ] && echo /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home || echo $(JAVA_HOME))
ANDROID_API ?= 26
NDK_DIR ?= $(shell [ -n "$(ANDROID_NDK_HOME)" ] && echo "$(ANDROID_NDK_HOME)" || ls -d "$(HOME)/Library/Android/sdk/ndk/"* 2>/dev/null | sort -V | tail -n 1)

help:
	@echo "Serein Developer Targets:"
	@echo "  make bootstrap        - Install gomobile & gobind"
	@echo "  make test-core        - Run Go 1.26 core tests with -race (default + with_singbox)"
	@echo "  make test-android     - Run Android JVM unit tests (all 8 protocols, YAML, Regex)"
	@echo "  make build-core-aar   - Bind 16 KB aligned libcore.aar (requires NDK r28+ & gomobile)"
	@echo "  make verify-16kb      - Verify 16 KB ELF LOAD alignment on jniLibs/*.so"
	@echo "  make verify-core-aar  - Verify 16 KB ELF LOAD alignment inside libcore.aar"
	@echo "  make android-debug    - Build Debug APK"
	@echo "  make android-release-apk - Build signed R8 Release APK"
	@echo "  make android-aab      - Build signed Google Play AAB"
	@echo "  make release-bundle   - Run tests, 16 KB check, Release APK & AAB"

bootstrap:
	go install golang.org/x/mobile/cmd/gomobile@latest
	go install golang.org/x/mobile/cmd/gobind@latest
	gomobile init

test-core:
	cd core && go vet ./... && go test -race -v ./... && go test -tags with_singbox -race -v ./router

test-android:
	cd android && JAVA_HOME="$(JAVA_HOME_17)" ./gradlew testDebugUnitTest

android-debug:
	cd android && JAVA_HOME="$(JAVA_HOME_17)" ./gradlew assembleDebug

android-release-apk:
	cd android && JAVA_HOME="$(JAVA_HOME_17)" ./gradlew assembleRelease

android-aab:
	cd android && JAVA_HOME="$(JAVA_HOME_17)" ./gradlew bundleRelease

release-bundle: test-android verify-16kb android-release-apk android-aab

verify-16kb:
	bash android/scripts/verify_16kb.sh android/app/src/main/jniLibs

verify-core-aar:
	@test -f android/app/libs/libcore.aar || (echo "libcore.aar not found; run 'make build-core-aar' first" && exit 1)
	@rm -rf /tmp/serein_aar_check && mkdir -p /tmp/serein_aar_check
	@unzip -q -o android/app/libs/libcore.aar -d /tmp/serein_aar_check
	@bash android/scripts/verify_16kb.sh /tmp/serein_aar_check/jni
	@rm -rf /tmp/serein_aar_check

build-core-aar:
	@test -n "$(NDK_DIR)" || (echo "ANDROID_NDK_HOME not set and no NDK found under ~/Library/Android/sdk/ndk" && exit 1)
	cd core && ANDROID_NDK_HOME="$(NDK_DIR)" CGO_LDFLAGS="-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384" \
		gomobile bind -v -androidapi $(ANDROID_API) \
		-target=android/arm64,android/armeabi-v7a,android/x86_64 \
		-o ../android/app/libs/libcore.aar ./bridge/mobile
	$(MAKE) verify-core-aar

build-engines:
	@echo "See engines/README.md to build libengine_<proto>.so using engines/build-engine.sh"
