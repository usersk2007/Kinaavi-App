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

#ifndef KINAAVI_ATMOS_SPATIALIZER_H
#define KINAAVI_ATMOS_SPATIALIZER_H

#include <cstddef>
#include <cstdint>
#include <vector>

namespace kinaavi {
namespace atmos {

/**
 * AtmosSpatializerEngine decodes multi-channel E-AC-3 JOC / AC-4 spatial object
 * beds (5.1.2 / 7.1.4) into true binaural HRTF spatial PCM for standard
 * headphones/speakers, while supporting bit-perfect ENCODING_E_AC3_JOC /
 * ENCODING_AC4 passthrough on hardware/USB DACs that support native Atmos.
 */
class AtmosSpatializerEngine {
public:
    AtmosSpatializerEngine();
    ~AtmosSpatializerEngine();

    AtmosSpatializerEngine(const AtmosSpatializerEngine&) = delete;
    AtmosSpatializerEngine& operator=(const AtmosSpatializerEngine&) = delete;

    /**
     * Configure the engine for a given input/output sample rate and channel layout.
     * Returns true on success.
     */
    bool configure(std::uint32_t sampleRateHz, std::uint32_t inputChannels,
                   std::uint32_t outputChannels) noexcept;

    /**
     * Process one frame of PCM. Input is interleaved, output is interleaved float.
     * Returns the number of output frames written (<= outputFrameCapacity).
     */
    std::size_t process(const float* input, std::size_t inputFrames,
                        float* output, std::size_t outputFrameCapacity) noexcept;

    /**
     * Flush any pending buffered audio. Returns frames written.
     */
    std::size_t flush(float* output, std::size_t outputFrameCapacity) noexcept;

    /**
     * Reset all internal state.
     */
    void reset() noexcept;

    /**
     * Enable/disable binaural HRTF spatialization. When disabled, input is
     * passed through unchanged (useful for bit-perfect passthrough on Atmos-capable
     * hardware).
     */
    void setSpatializationEnabled(bool enabled) noexcept;

    /**
     * Whether spatialization is currently enabled.
     */
    bool isSpatializationEnabled() const noexcept;

    /**
     * Set output gain (0.0 = silence, 1.0 = unity).
     */
    void setGain(float gain) noexcept;

private:
    struct Impl;
    Impl* impl_;
};

}  // namespace atmos
}  // namespace kinaavi

#endif  // KINAAVI_ATMOS_SPATIALIZER_H
