package ru.rs.jopds.library.api;

import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.rs.jopds.library.BookFileService;
import ru.rs.jopds.library.BookFileService.Download;
import ru.rs.jopds.library.Fb2AnnotationService;

import java.nio.charset.StandardCharsets;

/**
 * REST API книг: скачивание файла из архива (как есть и в zip) и аннотация FB2.
 * Книга не найдена или файл недоступен — {@code {"error": "причина"}} (см. GlobalExceptionHandler)
 */
@RestController
@RequestMapping("/api/books")
@RequiredArgsConstructor
public class BookRestController {

    private final BookFileService bookFileService;
    private final Fb2AnnotationService annotationService;

    /** Скачивает файл книги из архива */
    @GetMapping("/download")
    public ResponseEntity<Resource> download(@RequestParam long bookId) {
        return attachment(bookFileService.download(bookFileService.requireBook(bookId)));
    }

    /** Скачивает файл fb2 в zip-архиве */
    @GetMapping("/download-zip")
    public ResponseEntity<Resource> downloadAsZip(@RequestParam long bookId) {
        return attachment(bookFileService.downloadAsZip(bookFileService.requireBook(bookId)));
    }

    /** Аннотация из fb2-файла книги; её нет — сообщение вместо аннотации */
    @GetMapping("/annotation")
    public AnnotationResponse annotation(@RequestParam long bookId) {
        return annotationService.read(bookFileService.requireBook(bookId))
                .map(AnnotationResponse::annotation)
                .orElseGet(() -> AnnotationResponse.message("Аннотация не найдена"));
    }

    /** Вложение отдаётся потоком: Spring закроет его (и архив) после отправки тела ответа */
    private static ResponseEntity<Resource> attachment(Download download) {
        ResponseEntity.BodyBuilder response = ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(download.fileName(), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM);
        return (download.size() >= 0 ? response.contentLength(download.size()) : response)
                .body(new InputStreamResource(download.content()));
    }
}
