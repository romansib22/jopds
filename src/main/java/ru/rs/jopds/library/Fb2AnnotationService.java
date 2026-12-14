package ru.rs.jopds.library;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import ru.rs.jopds.catalog.BookEntity;
import ru.rs.jopds.library.BookArchiveService.BookFile;
import ru.rs.jopds.shared.web.ApiException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import java.util.Optional;

/**
 * Аннотация FB2: читается из начала файла книги, целиком файл не разбирается.
 * Битый или экзотический fb2 — не ошибка: аннотации просто нет
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class Fb2AnnotationService {

    /** Аннотация лежит в description в начале файла: 200 КБ хватает с запасом */
    private static final int HEAD_BYTES = 200 * 1024;

    /** Byte Order Mark в начале файла */
    private static final char BOM = 0xFEFF;

    private static final String XML_DECLARATION = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>";
    private static final String FB2_NAMESPACE = "http://www.gribuser.ru/xml/fictionbook/2.0";
    private static final String FICTIONBOOK_OPEN = "<FictionBook";
    private static final String FICTIONBOOK_CLOSE = "</FictionBook>";
    private static final String DESCRIPTION_OPEN = "<description";
    private static final String DESCRIPTION_CLOSE = "</description>";
    private static final String TITLE_INFO_CLOSE = "</title-info>";

    private final BookFileService bookFileService;

    /**
     * Аннотация из начала fb2-файла книги.
     *
     * @throws ApiException другой формат — 400, каталог не настроен — 400, файла нет — 404
     */
    public Optional<String> read(BookEntity book) {
        if (!BookFileService.isFb2(book)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Аннотация доступна только для формата FB2");
        }
        try (BookFile file = bookFileService.openFile(book)) {
            byte[] head = file.content().readNBytes(HEAD_BYTES);
            return head.length == 0
                    ? Optional.empty()
                    : extractAnnotation(completeXml(new String(head, charsetOf(head))));
        } catch (IOException e) {
            log.error("Ошибка при чтении файла книги {}: {}", book.getId(), e.getMessage(), e);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Ошибка при чтении файла книги");
        }
    }

    /**
     * Дополняет прочитанный кусок закрывающими тегами: за 200 КБ файл может не закончиться,
     * а парсеру нужен целый документ. Кусок обрезается по концу description, а его нет — по концу title-info
     */
    private static String completeXml(String head) {
        int descriptionEnd = head.indexOf(DESCRIPTION_CLOSE);
        if (descriptionEnd > 0) {
            String description = head.substring(0, descriptionEnd + DESCRIPTION_CLOSE.length());
            return closeTag(description, FICTIONBOOK_OPEN, FICTIONBOOK_CLOSE);
        }
        int titleInfoEnd = head.indexOf(TITLE_INFO_CLOSE);
        if (titleInfoEnd > 0) {
            String titleInfo = closeTag(head.substring(0, titleInfoEnd + TITLE_INFO_CLOSE.length()),
                    DESCRIPTION_OPEN, DESCRIPTION_CLOSE);
            return closeTag(titleInfo, FICTIONBOOK_OPEN, FICTIONBOOK_CLOSE);
        }
        // Закрывающих тегов в куске нет — разбираем что есть
        return head;
    }

    /** Дописывает закрывающий тег, если открывающий есть в куске, а закрывающего в нём нет */
    private static String closeTag(String xml, String openingTag, String closingTag) {
        return xml.contains(openingTag) && !xml.contains(closingTag) ? xml + closingTag : xml;
    }

    /** Аннотация из XML; битый или экзотический fb2 — не ошибка: аннотации просто нет */
    private static Optional<String> extractAnnotation(String xml) {
        if (xml.isBlank()) {
            return Optional.empty();
        }
        try {
            Element annotation = first(first(parse(xml).getDocumentElement(), "title-info"), "annotation");
            if (annotation == null) {
                return Optional.empty();
            }
            String text = textOf(annotation);
            return text.isBlank() ? Optional.empty() : Optional.of(text);
        } catch (ParserConfigurationException | SAXException | IOException e) {
            log.debug("Ошибка при разборе XML для извлечения аннотации: {}", e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Разбирает XML в DOM. Содержимое fb2 — недоверенный XML (файлы из библиотечных
     * архивов), поэтому DOCTYPE и внешние сущности запрещены: без этого злой файл
     * мог бы читать локальные файлы (file://) или ходить по сети (http://) через сущности
     */
    private static Document parse(String xml) throws ParserConfigurationException, SAXException, IOException {
        // Удаляем BOM (Byte Order Mark), если он есть, и добавляем XML-декларацию, если её нет
        String document = xml.charAt(0) == BOM ? xml.substring(1).trim() : xml.trim();
        if (!document.startsWith("<?xml")) {
            document = XML_DECLARATION + document;
        }

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setIgnoringElementContentWhitespace(false);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        return builder.parse(new InputSource(new StringReader(document)));
    }

    /** Первый потомок с таким тегом — в пространстве имён FB2, а его нет — без пространства имён */
    private static Element first(Element parent, String tag) {
        if (parent == null) {
            return null;
        }
        NodeList namespaced = parent.getElementsByTagNameNS(FB2_NAMESPACE, tag);
        NodeList nodes = namespaced.getLength() > 0 ? namespaced : parent.getElementsByTagName(tag);
        return nodes.getLength() > 0 ? (Element) nodes.item(0) : null;
    }

    /** Текст элемента вместе с вложенными: абзац p даёт пустую строку, empty-line — перевод строки */
    private static String textOf(Element element) {
        StringBuilder text = new StringBuilder();
        NodeList children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node.getNodeType() == Node.TEXT_NODE) {
                text.append(node.getTextContent());
            } else if (node.getNodeType() == Node.ELEMENT_NODE) {
                Element child = (Element) node;
                String childText = textOf(child);
                if ("p".equals(child.getTagName())) {
                    text.append(childText).append("\n\n");
                } else if ("empty-line".equals(child.getTagName())) {
                    text.append("\n");
                } else {
                    text.append(childText);
                }
            }
        }
        return text.toString().trim();
    }

    /**
     * Кодировка fb2 из XML-декларации; не указана или неизвестна — UTF-8
     */
    private static Charset charsetOf(byte[] head) {
        String xmlStart = new String(head, 0, Math.min(head.length, 1000), StandardCharsets.UTF_8);
        int encodingStart = xmlStart.indexOf("encoding=\"");
        if (encodingStart > 0) {
            encodingStart += "encoding=\"".length();
            int encodingEnd = xmlStart.indexOf("\"", encodingStart);
            if (encodingEnd > 0) {
                String encoding = xmlStart.substring(encodingStart, encodingEnd);
                try {
                    return Charset.forName(encoding);
                } catch (IllegalCharsetNameException | UnsupportedCharsetException e) {
                    log.debug("Не удалось определить кодировку {}, используем UTF-8", encoding);
                }
            }
        }
        return StandardCharsets.UTF_8;
    }
}
