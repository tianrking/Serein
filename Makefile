.PHONY: test-core test-android android-debug android-aab verify-16kb build-core-aar

JAVA_HOME_17 := $(shell [ -d /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ] && echo /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home || echo $(JAVA_HOME))

test-core:
	cd core && go test -v ./...

test-android:
	cd android && JAVA_HOME="$(JAVA_HOME_17)" ./gradlew testDebugUnitTest

android-debug:
	cd android && JAVA_HOME="$(JAVA_HOME_17)" ./gradlew assembleDebug

android-aab:
	cd android && JAVA_HOME="$(JAVA_HOME_17)" ./gradlew bundleRelease

verify-16kb:
	bash android/scripts/verify_16kb.sh android/app/src/main/jniLibs

build-core-aar:
	cd core && CGO_LDFLAGS="-Wl,-z,max-page-size=16384" gomobile bind -v -androidapi 26 -target=android/arm64,android/armeabi-v7a,android/x86_64 -o ../android/app/libs/libcore.aar ./bridge/mobile
