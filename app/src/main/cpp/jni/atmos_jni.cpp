/*
 * Copyright (C) 2026 Kinaavi Authors
 *
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of Kinaavi.
 *
 * Kinaavi is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * Kinaavi is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Kinaavi. If not, see <https://www.gnu.org/licenses/>.
 */

#include "atmos_spatializer.h"

#include <jni.h>

#include <cstdint>
#include <new>

namespace {

using kinaavi::atmos::AtmosSpatializerEngine;

AtmosSpatializerEngine* fromHandle(jlong handle) noexcept {
    return reinterpret_cast<AtmosSpatializerEngine*>(
        static_cast<std::uintptr_t>(handle));
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_music_kinaavi_playback_atmos_AtmosSpatializerNative_nativeCreate(
    JNIEnv*, jobject) {
    const auto pointer = reinterpret_cast<std::uintptr_t>(
        new (std::nothrow) AtmosSpatializerEngine());
    return static_cast<jlong>(pointer);
}

extern "C" JNIEXPORT void JNICALL
Java_com_music_kinaavi_playback_atmos_AtmosSpatializerNative_nativeDestroy(
    JNIEnv*, jobject, jlong handle) {
    delete fromHandle(handle);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_music_kinaavi_playback_atmos_AtmosSpatializerNative_nativeConfigure(
    JNIEnv*, jobject, jlong handle,
    jint sampleRateHz, jint inputChannels, jint outputChannels) {
    if (auto* engine = fromHandle(handle); engine != nullptr) {
        return engine->configure(static_cast<std::uint32_t>(sampleRateHz),
                                 static_cast<std::uint32_t>(inputChannels),
                                 static_cast<std::uint32_t>(outputChannels))
            ? JNI_TRUE
            : JNI_FALSE;
    }
    return JNI_FALSE;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_music_kinaavi_playback_atmos_AtmosSpatializerNative_nativeProcess(
    JNIEnv* env, jobject, jlong handle,
    jobject inputBuffer, jint inputByteOffset,
    jobject outputBuffer, jint outputByteOffset,
    jint frameCount) {
    auto* engine = fromHandle(handle);
    if (engine == nullptr) return 0;

    auto* input = static_cast<const float*>(
        env->GetDirectBufferAddress(inputBuffer));
    auto* output = static_cast<float*>(
        env->GetDirectBufferAddress(outputBuffer));
    const jlong inCap = env->GetDirectBufferCapacity(inputBuffer);
    const jlong outCap = env->GetDirectBufferCapacity(outputBuffer);

    if (input == nullptr || output == nullptr || inCap < 0 || outCap < 0 ||
        inputByteOffset < 0 || outputByteOffset < 0 || frameCount <= 0) {
        return 0;
    }

    const std::size_t inOff = static_cast<std::size_t>(inputByteOffset);
    const std::size_t outOff = static_cast<std::size_t>(outputByteOffset);
    if (inOff > static_cast<std::size_t>(inCap) ||
        outOff > static_cast<std::size_t>(outCap)) {
        return 0;
    }

    const std::size_t frames = static_cast<std::size_t>(frameCount);
    const std::size_t written = engine->process(
        input + inOff / sizeof(float), frames,
        output + outOff / sizeof(float),
        (static_cast<std::size_t>(outCap) - outOff) / sizeof(float));
    return static_cast<jint>(written);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_music_kinaavi_playback_atmos_AtmosSpatializerNative_nativeFlush(
    JNIEnv* env, jobject, jlong handle,
    jobject outputBuffer, jint outputByteOffset) {
    auto* engine = fromHandle(handle);
    if (engine == nullptr) return 0;

    auto* output = static_cast<float*>(
        env->GetDirectBufferAddress(outputBuffer));
    const jlong outCap = env->GetDirectBufferCapacity(outputBuffer);
    if (output == nullptr || outCap < 0 || outputByteOffset < 0) return 0;

    const std::size_t outOff = static_cast<std::size_t>(outputByteOffset);
    if (outOff > static_cast<std::size_t>(outCap)) return 0;

    const std::size_t written = engine->flush(
        output + outOff / sizeof(float),
        (static_cast<std::size_t>(outCap) - outOff) / sizeof(float));
    return static_cast<jint>(written);
}

extern "C" JNIEXPORT void JNICALL
Java_com_music_kinaavi_playback_atmos_AtmosSpatializerNative_nativeReset(
    JNIEnv*, jobject, jlong handle) {
    if (auto* engine = fromHandle(handle); engine != nullptr) {
        engine->reset();
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_music_kinaavi_playback_atmos_AtmosSpatializerNative_nativeSetSpatializationEnabled(
    JNIEnv*, jobject, jlong handle, jboolean enabled) {
    if (auto* engine = fromHandle(handle); engine != nullptr) {
        engine->setSpatializationEnabled(enabled == JNI_TRUE);
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_music_kinaavi_playback_atmos_AtmosSpatializerNative_nativeIsSpatializationEnabled(
    JNIEnv*, jobject, jlong handle) {
    if (auto* engine = fromHandle(handle); engine != nullptr) {
        return engine->isSpatializationEnabled() ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_music_kinaavi_playback_atmos_AtmosSpatializerNative_nativeSetGain(
    JNIEnv*, jobject, jlong handle, jfloat gain) {
    if (auto* engine = fromHandle(handle); engine != nullptr) {
        engine->setGain(gain);
    }
}
