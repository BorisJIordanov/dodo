package com.dodo.api;

import com.dodo.camera.Camera;
import com.dodo.camera.CameraDirection;
import com.dodo.camera.CameraService;
import com.dodo.camera.CameraStatus;
import com.dodo.camera.PlateReader;
import com.dodo.camera.PlateReading;
import com.dodo.camera.SourceKind;
import com.dodo.camera.VideoSource;
import com.dodo.common.NotFoundException;
import com.dodo.lot.ParkingLotRepository;
import com.dodo.recognition.MatchType;
import com.dodo.recognition.RecognitionEvent;
import com.dodo.recognition.RecognitionEventRepository;
import com.dodo.vehicle.PlateNumber;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Cameras and what they have read. Operators switch cameras on and off, administrators choose the source. */
@RestController
@RequestMapping("/api")
class CameraController {

    private static final Limit LATEST = Limit.of(50);

    private final CameraService cameras;
    private final PlateReader reader;
    private final ParkingLotRepository lots;
    private final RecognitionEventRepository recognitions;

    CameraController(CameraService cameras, PlateReader reader, ParkingLotRepository lots,
            RecognitionEventRepository recognitions) {
        this.cameras = cameras;
        this.reader = reader;
        this.lots = lots;
        this.recognitions = recognitions;
    }

    @GetMapping("/lots/{lotId}/cameras")
    List<CameraView> all(@PathVariable UUID lotId, HttpServletRequest caller) {
        requireLot(lotId);
        return cameras.of(lotId).stream().map(camera -> view(camera, caller)).toList();
    }

    @PostMapping("/lots/{lotId}/cameras")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public CameraView add(@PathVariable UUID lotId, @Valid @RequestBody NewCamera request, HttpServletRequest caller) {
        return view(cameras.add(lotId, request.name(), request.direction(), request.source().toSource()), caller);
    }

    @PutMapping("/cameras/{cameraId}/source")
    @PreAuthorize("hasRole('ADMIN')")
    public CameraView changeSource(@PathVariable UUID cameraId, @Valid @RequestBody Source request,
            HttpServletRequest caller) {
        return view(cameras.changeSource(cameraId, request.toSource()), caller);
    }

    @PutMapping("/cameras/{cameraId}/power")
    CameraView switchPower(@PathVariable UUID cameraId, @Valid @RequestBody Power request, HttpServletRequest caller) {
        return view(cameras.switchTo(cameraId, request.on()), caller);
    }

    /** The latest plates at the exit, newest first. NONE waits for an operator. */
    @GetMapping("/lots/{lotId}/recognitions")
    @Transactional(readOnly = true)
    public List<RecognitionView> recognitions(@PathVariable UUID lotId) {
        requireLot(lotId);
        return recognitions.findLatest(lotId, LATEST).stream().map(RecognitionView::of).toList();
    }

    /** Reads the plate in one photo and does nothing else, to try out the light and the angle. */
    @PostMapping("/plate-readings")
    PhotoView read(@RequestParam MultipartFile photo) throws IOException {
        return reader.read(photo.getBytes()).map(PhotoView::of).orElse(new PhotoView(null, null));
    }

    private void requireLot(UUID lotId) {
        if (!lots.existsById(lotId)) {
            throw new NotFoundException("Parking lot", lotId);
        }
    }

    /** Only administrators see the address, because it may contain a password. */
    private CameraView view(Camera camera, HttpServletRequest caller) {
        String address = caller.isUserInRole("ADMIN") ? camera.source().address() : null;
        return new CameraView(camera.id(), camera.name(), camera.direction(), camera.source().kind(), address,
                cameras.statusOf(camera));
    }

    record NewCamera(@NotBlank String name, @NotNull CameraDirection direction, @NotNull @Valid Source source) {
    }

    record Source(@NotNull SourceKind kind, @NotBlank String address) {

        VideoSource toSource() {
            return new VideoSource(kind, address);
        }
    }

    record Power(@NotNull Boolean on) {
    }

    record CameraView(UUID id, String name, CameraDirection direction, SourceKind sourceKind, String sourceAddress,
            CameraStatus status) {
    }

    /** Both are null when no plate was found. */
    record PhotoView(String plate, Integer confidence) {

        static PhotoView of(PlateReading reading) {
            return new PhotoView(reading.plate().value(), reading.confidence());
        }
    }

    record RecognitionView(UUID id, String plateRead, String plateMatched, MatchType match, Integer confidence,
            UUID sessionId, Instant capturedAt) {

        static RecognitionView of(RecognitionEvent event) {
            return new RecognitionView(event.id(), event.plateRead().value(),
                    event.plateMatched().map(PlateNumber::value).orElse(null), event.matchType(),
                    event.confidence().orElse(null),
                    event.session().map(session -> session.id()).orElse(null), event.capturedAt());
        }
    }
}
