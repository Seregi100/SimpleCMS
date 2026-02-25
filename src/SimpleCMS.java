import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.Executors;

/**
 * Простейшая CMS с поддержкой загрузки изображений.
 * Страницы хранятся в памяти, изображения сохраняются в папку uploads/.
 * Сервер раздаёт и страницы (динамически генерируемый HTML), и статические файлы из uploads/.
 */
public class SimpleCMS {

    static class Page {
        String title;
        String content;

        Page(String title, String content) {
            this.title = title;
            this.content = content;
        }
    }

    private static List<Page> pages = new ArrayList<>();
    private static Scanner scanner = new Scanner(System.in);
    private static HttpServer server;
    private static final int PORT = 8080;
    private static final String UPLOAD_DIR = "uploads";

    public static void main(String[] args) {
        // Создаём папку для загрузок, если её нет
        createUploadDir();

        // Запуск HTTP-сервера
        startServer();

        boolean exit = false;
        while (!exit) {
            printMenu();
            String choice = scanner.nextLine();
            switch (choice) {
                case "1":
                    addPage();
                    break;
                case "2":
                    deletePage();
                    break;
                case "3":
                    editPage();
                    break;
                case "4":
                    uploadImage();
                    break;
                case "5":
                    exit = true;
                    stopServer();
                    System.out.println("Выход из программы.");
                    break;
                default:
                    System.out.println("Неверный ввод. Пожалуйста, выберите пункт из меню.");
            }
        }
        scanner.close();
    }

    /** Создаёт директорию для загружаемых изображений. */
    private static void createUploadDir() {
        File dir = new File(UPLOAD_DIR);
        if (!dir.exists()) {
            if (dir.mkdir()) {
                System.out.println("Создана папка для загрузок: " + UPLOAD_DIR);
            } else {
                System.err.println("Не удалось создать папку для загрузок: " + UPLOAD_DIR);
            }
        }
    }

    private static void startServer() {
        try {
            server = HttpServer.create(new InetSocketAddress(PORT), 0);
            server.createContext("/", new SiteHandler());
            server.createContext("/uploads", new StaticFileHandler(UPLOAD_DIR));
            server.setExecutor(Executors.newCachedThreadPool());
            server.start();
            System.out.println("Сервер запущен. Откройте браузер и перейдите по адресу: http://localhost:" + PORT);
        } catch (IOException e) {
            System.err.println("Не удалось запустить сервер на порту " + PORT + ": " + e.getMessage());
            System.err.println("Просмотр сайта в браузере будет недоступен.");
        }
    }

    private static void stopServer() {
        if (server != null) {
            server.stop(0);
            System.out.println("Сервер остановлен.");
        }
    }

    /** Обработчик главной страницы: генерирует HTML со списком страниц. */
    static class SiteHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String response = generateHtml();
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(200, response.getBytes("UTF-8").length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response.getBytes("UTF-8"));
            }
        }

        private String generateHtml() {
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            pw.println("<!DOCTYPE html>");
            pw.println("<html>");
            pw.println("<head><meta charset='UTF-8'><title>Мой сайт (CMS)</title>");
            pw.println("<style>");
            pw.println("body { font-family: Arial, sans-serif; margin: 20px; }");
            pw.println(".page { border: 1px solid #ccc; padding: 10px; margin-bottom: 20px; border-radius: 5px; }");
            pw.println("h1 { color: #333; }");
            pw.println("img { max-width: 100%; height: auto; }");
            pw.println("</style>");
            pw.println("</head>");
            pw.println("<body>");
            pw.println("<h1>Мой сайт</h1>");

            if (pages.isEmpty()) {
                pw.println("<p>Сайт пока пуст. Добавьте страницы через консольное меню.</p>");
            } else {
                for (Page p : pages) {
                    pw.println("<div class='page'>");
                    pw.println("<h2>" + escapeHtml(p.title) + "</h2>");
                    // Содержимое может содержать HTML-теги (например, <img>), поэтому не экранируем его полностью.
                    pw.println("<div>" + p.content + "</div>");
                    pw.println("</div>");
                }
            }

            pw.println("</body>");
            pw.println("</html>");
            return sw.toString();
        }

        private String escapeHtml(String text) {
            if (text == null) return "";
            return text.replace("&", "&amp;")
                       .replace("<", "&lt;")
                       .replace(">", "&gt;")
                       .replace("\"", "&quot;");
        }
    }

    /** Обработчик для статических файлов (изображений) из папки uploads. */
    static class StaticFileHandler implements HttpHandler {
        private final String basePath;

        public StaticFileHandler(String basePath) {
            this.basePath = basePath;
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String requestedPath = exchange.getRequestURI().getPath();
            // Убираем контекст "/uploads" из пути
            String relativePath = requestedPath.substring("/uploads".length());
            // Защита от directory traversal
            Path filePath = Paths.get(basePath, relativePath).normalize();
            if (!filePath.startsWith(Paths.get(basePath).normalize())) {
                exchange.sendResponseHeaders(403, -1); // Forbidden
                return;
            }

            File file = filePath.toFile();
            if (file.exists() && !file.isDirectory()) {
                String mime = Files.probeContentType(filePath);
                if (mime == null) mime = "application/octet-stream";
                exchange.getResponseHeaders().set("Content-Type", mime);
                exchange.sendResponseHeaders(200, file.length());
                try (OutputStream os = exchange.getResponseBody();
                     FileInputStream fis = new FileInputStream(file)) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = fis.read(buffer)) != -1) {
                        os.write(buffer, 0, count);
                    }
                }
            } else {
                exchange.sendResponseHeaders(404, -1);
            }
        }
    }

    // ---------- Методы управления контентом ----------

    private static void printMenu() {
        System.out.println("\n--- Простейшая CMS ---");
        System.out.println("1. Добавить страницу");
        System.out.println("2. Удалить страницу");
        System.out.println("3. Редактировать страницу");
        System.out.println("4. Загрузить изображение");
        System.out.println("5. Выход");
        System.out.print("Выберите действие: ");
    }

    private static void addPage() {
        System.out.print("Введите заголовок страницы: ");
        String title = scanner.nextLine();
        System.out.print("Введите содержимое страницы (можно использовать HTML-теги, например <img src='/uploads/...'>): ");
        String content = scanner.nextLine();
        pages.add(new Page(title, content));
        System.out.println("Страница \"" + title + "\" успешно добавлена.");
    }

    private static void deletePage() {
        if (pages.isEmpty()) {
            System.out.println("Нет страниц для удаления.");
            return;
        }
        listPages();
        System.out.print("Введите номер страницы для удаления: ");
        int index;
        try {
            index = Integer.parseInt(scanner.nextLine()) - 1;
        } catch (NumberFormatException e) {
            System.out.println("Ошибка: введите число.");
            return;
        }
        if (index >= 0 && index < pages.size()) {
            Page removed = pages.remove(index);
            System.out.println("Страница \"" + removed.title + "\" удалена.");
        } else {
            System.out.println("Страницы с таким номером не существует.");
        }
    }

    private static void editPage() {
        if (pages.isEmpty()) {
            System.out.println("Нет страниц для редактирования.");
            return;
        }
        listPages();
        System.out.print("Введите номер страницы для редактирования: ");
        int index;
        try {
            index = Integer.parseInt(scanner.nextLine()) - 1;
        } catch (NumberFormatException e) {
            System.out.println("Ошибка: введите число.");
            return;
        }
        if (index >= 0 && index < pages.size()) {
            Page page = pages.get(index);
            System.out.println("Редактирование страницы \"" + page.title + "\"");
            System.out.print("Новый заголовок (оставьте пустым, чтобы оставить \"" + page.title + "\"): ");
            String newTitle = scanner.nextLine();
            if (!newTitle.trim().isEmpty()) {
                page.title = newTitle;
            }
            System.out.print("Новое содержимое (оставьте пустым, чтобы оставить текущее): ");
            String newContent = scanner.nextLine();
            if (!newContent.trim().isEmpty()) {
                page.content = newContent;
            }
            System.out.println("Страница обновлена.");
        } else {
            System.out.println("Страницы с таким номером не существует.");
        }
    }

    private static void uploadImage() {
        System.out.print("Введите путь к изображению на вашем компьютере: ");
        String filePath = scanner.nextLine();
        File sourceFile = new File(filePath);
        if (!sourceFile.exists() || !sourceFile.isFile()) {
            System.out.println("Файл не существует или это не файл.");
            return;
        }

        // Проверяем, что это похоже на изображение (по расширению)
        String name = sourceFile.getName();
        String ext = "";
        int dotIndex = name.lastIndexOf('.');
        if (dotIndex > 0) {
            ext = name.substring(dotIndex + 1).toLowerCase();
        }
        List<String> imageExts = List.of("jpg", "jpeg", "png", "gif", "bmp", "svg", "webp");
        if (!imageExts.contains(ext)) {
            System.out.print("Файл имеет расширение " + ext + ", которое может не быть изображением. Всё равно продолжить? (y/N): ");
            String answer = scanner.nextLine();
            if (!answer.equalsIgnoreCase("y")) {
                System.out.println("Загрузка отменена.");
                return;
            }
        }

        // Копируем файл в папку uploads с тем же именем (если файл с таким именем уже существует, добавляем суффикс)
        File destFile = new File(UPLOAD_DIR, name);
        int counter = 1;
        while (destFile.exists()) {
            String baseName = name.substring(0, dotIndex > 0 ? dotIndex : name.length());
            String newName = baseName + "_" + counter + (dotIndex > 0 ? "." + ext : "");
            destFile = new File(UPLOAD_DIR, newName);
            counter++;
        }

        try {
            Files.copy(sourceFile.toPath(), destFile.toPath(), StandardCopyOption.COPY_ATTRIBUTES);
            System.out.println("Изображение загружено. Доступно по адресу: http://localhost:" + PORT + "/uploads/" + destFile.getName());
            System.out.println("Вы можете вставить его на страницу с помощью тега <img src='/uploads/" + destFile.getName() + "'>");
        } catch (IOException e) {
            System.out.println("Ошибка при копировании файла: " + e.getMessage());
        }
    }

    private static void listPages() {
        System.out.println("Список страниц:");
        for (int i = 0; i < pages.size(); i++) {
            System.out.println((i + 1) + ". " + pages.get(i).title);
        }
    }
}