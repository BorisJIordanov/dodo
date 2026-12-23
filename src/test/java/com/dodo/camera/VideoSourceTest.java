package com.dodo.camera;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dodo.common.InvalidInputException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class VideoSourceTest {

    @ParameterizedTest
    @CsvSource({
            "WEBCAM, 0",
            "STREAM, http://192.168.1.20:8080/video",
            "STREAM, rtsp://user:secret@192.168.1.20/live",
            "FILE, C:\\videos\\gate.mp4",
            "YOUTUBE, https://www.youtube.com/watch?v=abc",
            "YOUTUBE, https://youtu.be/abc",
    })
    void acceptsEveryKindOfSource(SourceKind kind, String address) {
        assertThat(new VideoSource(kind, address).toString()).doesNotContain("secret");
    }

    @ParameterizedTest
    @CsvSource({
            "WEBCAM, front",
            "WEBCAM, -1",
            "STREAM, file:///etc/passwd",
            "STREAM, 192.168.1.20:8080",
            "STREAM, not a link",
            "FILE, ' '",
            "YOUTUBE, http://www.youtube.com/watch?v=abc",
            "YOUTUBE, https://youtube.com.example.com/watch?v=abc",
            "YOUTUBE, --exec=something",
    })
    void refusesAWrongAddress(SourceKind kind, String address) {
        assertThatThrownBy(() -> new VideoSource(kind, address)).isInstanceOf(InvalidInputException.class);
    }
}
