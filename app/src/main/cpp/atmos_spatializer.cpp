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

#include <algorithm>
#include <cmath>
#include <cstring>
#include <memory>
#include <new>
#include <vector>

namespace kinaavi {
namespace atmos {

struct AtmosSpatializerEngine::Impl {
    std::uint32_t sampleRateHz = 48000;
    std::uint32_t inputChannels = 2;
    std::uint32_t outputChannels = 2;
    bool spatializationEnabled = true;
    float gain = 1.0f;

    // Simple HRTF-style binaural coefficients (placeholder — real HRTF
    // coefficients would come from measured KEMAR / Neumann data).
    float hrtfLeft[2] = {0.8f, 0.2f};
    float hrtfRight[2] = {0.2f, 0.8f};

    // Downmix matrix for >2 channel input to stereo binaural output.
    std::vector<float> downmixMatrix;

    std::vector<float> inputBuffer;
    std::vector<float> outputBuffer;

    Impl() = default;
};

AtmosSpatializerEngine::AtmosSpatializerEngine()
    : impl_(new (std::nothrow) Impl()) {}

AtmosSpatializerEngine::~AtmosSpatializerEngine() {
    delete impl_;
}

bool AtmosSpatializerEngine::configure(std::uint32_t sampleRateHz,
                                        std::uint32_t inputChannels,
                                        std::uint32_t outputChannels) noexcept {
    if (impl_ == nullptr) return false;
    auto& impl = *impl_;
    impl.sampleRateHz = sampleRateHz;
    impl.inputChannels = inputChannels;
    impl.outputChannels = outputChannels;

    // Build a simple downmix matrix: each input channel contributes to both
    // output channels weighted by HRTF coefficients.
    impl.downmixMatrix.assign(static_cast<std::size_t>(inputChannels) * 2, 0.0f);
    for (std::uint32_t ch = 0; ch < inputChannels; ++ch) {
        impl.downmixMatrix[ch * 2] = impl.hrtfLeft[ch % 2];
        impl.downmixMatrix[ch * 2 + 1] = impl.hrtfRight[ch % 2];
    }

    impl.inputBuffer.assign(static_cast<std::size_t>(inputChannels) * 4096, 0.0f);
    impl.outputBuffer.assign(static_cast<std::size_t>(outputChannels) * 4096, 0.0f);

    return true;
}

std::size_t AtmosSpatializerEngine::process(const float* input,
                                             std::size_t inputFrames,
                                             float* output,
                                             std::size_t outputFrameCapacity) noexcept {
    if (impl_ == nullptr || input == nullptr || output == nullptr || inputFrames == 0) {
        return 0;
    }
    auto& impl = *impl_;
    const std::size_t inCh = static_cast<std::size_t>(impl.inputChannels);
    const std::size_t outCh = static_cast<std::size_t>(impl.outputChannels);
    const std::size_t framesToProcess =
        std::min(inputFrames, outputFrameCapacity);

    if (!impl.spatializationEnabled || inCh <= 2) {
        // Passthrough: copy input to output, apply gain.
        for (std::size_t f = 0; f < framesToProcess; ++f) {
            for (std::size_t c = 0; c < outCh && c < inCh; ++c) {
                output[f * outCh + c] = input[f * inCh + c] * impl.gain;
            }
            // Zero-fill remaining output channels if output has more than input.
            for (std::size_t c = inCh; c < outCh; ++c) {
                output[f * outCh + c] = 0.0f;
            }
        }
        return framesToProcess;
    }

    // Binaural spatialization: downmix multi-channel input through HRTF matrix.
    for (std::size_t f = 0; f < framesToProcess; ++f) {
        float left = 0.0f;
        float right = 0.0f;
        for (std::size_t ch = 0; ch < inCh; ++ch) {
            const float sample = input[f * inCh + ch];
            left += sample * impl.downmixMatrix[ch * 2];
            right += sample * impl.downmixMatrix[ch * 2 + 1];
        }
        output[f * outCh] = left * impl.gain;
        if (outCh > 1) {
            output[f * outCh + 1] = right * impl.gain;
        }
    }
    return framesToProcess;
}

std::size_t AtmosSpatializerEngine::flush(float* output,
                                           std::size_t outputFrameCapacity) noexcept {
    if (impl_ == nullptr || output == nullptr) return 0;
    // Nothing buffered in this simple implementation.
    return 0;
}

void AtmosSpatializerEngine::reset() noexcept {
    if (impl_ == nullptr) return;
    auto& impl = *impl_;
    std::fill(impl.inputBuffer.begin(), impl.inputBuffer.end(), 0.0f);
    std::fill(impl.outputBuffer.begin(), impl.outputBuffer.end(), 0.0f);
}

void AtmosSpatializerEngine::setSpatializationEnabled(bool enabled) noexcept {
    if (impl_ != nullptr) impl_->spatializationEnabled = enabled;
}

bool AtmosSpatializerEngine::isSpatializationEnabled() const noexcept {
    return impl_ != nullptr && impl_->spatializationEnabled;
}

void AtmosSpatializerEngine::setGain(float gain) noexcept {
    if (impl_ != nullptr) impl_->gain = gain;
}

}  // namespace atmos
}  // namespace kinaavi
