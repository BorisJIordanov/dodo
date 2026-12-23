package com.dodo.camera;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Opens a source. This may take seconds, because a stream or YouTube has to answer first. */
@Component
class VideoOpener {

    private static final int YOUTUBE_SECONDS = 60;

    private final String youtubeProgram;

    /** @param youtubeProgram the yt-dlp program, which finds the video behind a YouTube link */
    VideoOpener(@Value("${dodo.camera.yt-dlp}") String youtubeProgram) {
        this.youtubeProgram = youtubeProgram;
    }

    Video open(VideoSource source) throws IOException, InterruptedException {
        return switch (source.kind()) {
            case WEBCAM -> Video.webcam(Integer.parseInt(source.address()));
            case STREAM -> Video.play(source.address());
            case FILE -> Video.play(existingFile(source.address()));
            case YOUTUBE -> Video.play(findYoutubeVideo(source.address()));
        };
    }

    private static String existingFile(String address) throws CameraException {
        try {
            Path path = Path.of(address).toAbsolutePath();
            if (Files.isRegularFile(path)) {
                return path.toString();
            }
        } catch (InvalidPathException notAPath) {
            // Answered below, the same way as a missing file.
        }
        throw new CameraException("There is no such video file on the server");
    }

    private String findYoutubeVideo(String link) throws IOException, InterruptedException {
        Process search;
        try {
            search = new ProcessBuilder(youtubeProgram, "--no-playlist", "--quiet", "--no-warnings",
                    "--format", "bestvideo[height<=1080][vcodec^=avc1]/best[height<=1080]", "--get-url", "--", link)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
        } catch (IOException missing) {
            throw new CameraException("YouTube links need the program yt-dlp, which is not installed on the server");
        }
        try {
            if (!search.waitFor(YOUTUBE_SECONDS, TimeUnit.SECONDS) || search.exitValue() != 0) {
                throw new CameraException("YouTube did not give the video. The link may be wrong or private.");
            }
            return new String(search.getInputStream().readAllBytes(), StandardCharsets.UTF_8)
                    .lines()
                    .findFirst()
                    .orElseThrow(() -> new CameraException("YouTube did not give the video"));
        } finally {
            search.destroyForcibly();
        }
    }
}
