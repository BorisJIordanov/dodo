package com.dodo.camera;

import com.dodo.common.InvalidInputException;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.net.URI;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/** What a camera is connected to. Checked here, so a wrong address is refused before the camera is switched. */
@Embeddable
public record VideoSource(
        @Enumerated(EnumType.STRING) @Column(name = "source_kind") SourceKind kind,
        @Column(name = "source_address") String address) {

    private static final Set<String> STREAM_SCHEMES = Set.of("http", "https", "rtsp");
    private static final Set<String> YOUTUBE_HOSTS =
            Set.of("youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be");

    public VideoSource {
        Objects.requireNonNull(kind, "kind");
        address = Objects.requireNonNull(address, "address").strip();
        boolean valid = switch (kind) {
            case WEBCAM -> address.matches("[0-9]{1,2}");
            case STREAM -> hasScheme(address, STREAM_SCHEMES);
            case FILE -> !address.isEmpty();
            case YOUTUBE -> hasScheme(address, Set.of("https")) && YOUTUBE_HOSTS.contains(host(address));
        };
        if (!valid) {
            throw new InvalidInputException(switch (kind) {
                case WEBCAM -> "A webcam is chosen by its number, starting from 0";
                case STREAM -> "A stream needs an http, https or rtsp link";
                case FILE -> "A video file needs its path";
                case YOUTUBE -> "This is not an https link to YouTube";
            });
        }
    }

    /** Leaves the address out, because a stream link may contain a password. */
    @Override
    public String toString() {
        return kind.name();
    }

    private static boolean hasScheme(String address, Set<String> schemes) {
        URI uri = parse(address);
        return uri != null && uri.getHost() != null && uri.getScheme() != null
                && schemes.contains(uri.getScheme().toLowerCase(Locale.ROOT));
    }

    private static String host(String address) {
        return parse(address).getHost().toLowerCase(Locale.ROOT);
    }

    private static URI parse(String address) {
        try {
            return URI.create(address);
        } catch (IllegalArgumentException notALink) {
            return null;
        }
    }
}
