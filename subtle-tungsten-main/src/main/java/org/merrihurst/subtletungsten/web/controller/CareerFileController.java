package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.CareerFiles;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.persistence.CareerFile;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Downloads the browser's career as a file, and takes an uploaded one as the browser's career, so that a career can
 * outlive the cookie it's kept by. A browser with a career must confirm that an upload replaces it.
 */
@Controller
public class CareerFileController {

    private static final String TOO_BIG = "That file is too big to be a career";

    private final ClientSession clientSession;
    private final CareerFiles files;

    public CareerFileController(ClientSession clientSession, CareerFiles files) {
        this.clientSession = clientSession;
        this.files = files;
    }

    @GetMapping("/career/download")
    public ResponseEntity<byte[]> download(HttpServletRequest request, HttpServletResponse response) {
        CareerFiles.Download download;
        try {
            download = files.download(clientSession.clientId(request, response)).orElseThrow(
                    () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "You have no career to download"));
        } catch (CareerFiles.Busy e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), e);
        }
        String name = "career-season-" + download.season() + "-week-" + download.week() + ".stcareer";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(name).build().toString())
                .cacheControl(CacheControl.noStore())
                .body(download.file());
    }

    /**
     * A form posted from another site arrives without the cookie, so {@link ClientSession} refuses it.
     */
    @PostMapping("/career/upload")
    public String upload(@RequestParam("file") MultipartFile file,
                         @RequestParam(name = "replace", defaultValue = "no") String replace,
                         HttpServletRequest request, HttpServletResponse response) {
        var clientId = clientSession.clientId(request, response);
        if (file.getSize() > CareerFile.MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, TOO_BIG);
        }
        try {
            files.upload(clientId, () -> bytes(file), "yes".equals(replace));
        } catch (CareerFile.Unreadable e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        } catch (CareerService.CareerExists e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage(), e);
        } catch (CareerFiles.Busy e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), e);
        }
        return CareerNotices.Done.UPLOADED.redirect("/career");
    }

    private static byte[] bytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * The error page for an upload over the server's limit, which is refused before {@link #upload} is called.
     */
    record TooBig(int status, String error, String reason, boolean career) {
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ModelAndView refuseTooBig() {
        ModelAndView page = PageModel.view("error", new TooBig(HttpStatus.CONTENT_TOO_LARGE.value(),
                HttpStatus.CONTENT_TOO_LARGE.getReasonPhrase(), TOO_BIG, true));
        page.setStatus(HttpStatus.CONTENT_TOO_LARGE);
        return page;
    }
}
