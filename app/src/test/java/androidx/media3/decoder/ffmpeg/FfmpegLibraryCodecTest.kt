package androidx.media3.decoder.ffmpeg

import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Test

class FfmpegLibraryCodecTest {

    @Test
    fun `dolby atmos and lossless spatial mime types map to ffmpeg decoders`() {
        assertEquals("eac3", FfmpegLibrary.getCodecName(MimeTypes.AUDIO_E_AC3))
        assertEquals("eac3", FfmpegLibrary.getCodecName(MimeTypes.AUDIO_E_AC3_JOC))
        assertEquals("ac4", FfmpegLibrary.getCodecName(MimeTypes.AUDIO_AC4))
        assertEquals("truehd", FfmpegLibrary.getCodecName(MimeTypes.AUDIO_TRUEHD))
        assertEquals("flac", FfmpegLibrary.getCodecName(MimeTypes.AUDIO_FLAC))
    }
}
