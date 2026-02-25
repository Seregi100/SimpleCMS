import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.Executors;

/**
 * Простейшая CMS с встроенным HTTP-сервером для просмотра сайта в браузере.
 * Все данные хранятся в памяти. Сервер запускается автоматически при старте программы.
 * Меню: добавление, удаление, редактирование страниц и выход.
 */
public class SimpleCMS {

    static class Page {
        String title;
        String content;

        Page(String title, String content) {
            this.title = title;
            this.content = content;
        }

        @Override
        public String toString() {
            return "Заголовок: " + title + "\nСодержимое:\n" + content + "\n";
        }
    }

    private static List<Page> pages = new ArrayList<>();
    private static Scanner scanner = new Scanner(System.in);
    private static HttpServer server;
    private static final int PORT = 8080;

    public static void main(String[] args) {
        // Запуск HTTP-сервера в фоновом потоке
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

    /**
     * Запускает HTTP-сервер на порту PORT.
     */
    private static void startServer() {
        try {
            server = HttpServer.create(new InetSocketAddress(PORT), 0);
            server.createContext("/", new SiteHandler());
            server.setExecutor(Executors.newCachedThreadPool());
            server.start();
            System.out.println("Сервер запущен. Откройте браузер и перейдите по адресу: http://localhost:" + PORT);
        } catch (IOException e) {
            System.err.println("Не удалось запустить сервер на порту " + PORT + ": " + e.getMessage());
            System.err.println("Просмотр сайта в браузере будет недоступен.");
        }
    }

    /**
     * Останавливает HTTP-сервер.
     */
    private static void stopServer() {
        if (server != null) {
            server.stop(0);
            System.out.println("Сервер остановлен.");
        }
    }

    /**
     * Обработчик HTTP-запросов.
     */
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

        /**
         * Формирует HTML-страницу со списком всех страниц.
         */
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
            pw.println("</style>");
            pw.println("</head>");
            pw.println("<body>");
            pw.println("<h1>Мой сайт</h1>");

            if (pages.isEmpty()) {
                pw.println("<p>Сайт пока пуст. Добавьте страницы через консольное меню.</p>");
            } else {
                for (int i = 0; i < pages.size(); i++) {
                    Page p = pages.get(i);
                    pw.println("<div class='page'>");
                    pw.println("<h2>" + escapeHtml(p.title) + "</h2>");
                    String contentWithBreaks = escapeHtml(p.content).replace("\n", "<br>");
                    pw.println("<div>" + contentWithBreaks + "</div>");
                    pw.println("</div>");
                }
            }

            pw.println("</body>");
            pw.println("</html>");
            return sw.toString();
        }

        /**
         * Экранирует специальные HTML-символы.
         */
        private String escapeHtml(String text) {
            if (text == null) return "";
            return text.replace("&", "&amp;")
                       .replace("<", "&lt;")
                       .replace(">", "&gt;")
                       .replace("\"", "&quot;");
        }
    }

    // ----- Методы управления контентом -----

    private static void printMenu() {
        System.out.println("\n--- Простейшая CMS ---");
        System.out.println("1. Добавить страницу");
        System.out.println("2. Удалить страницу");
        System.out.println("3. Редактировать страницу");
        System.out.println("4. Выход");
        System.out.print("Выберите действие: ");
    }

    private static void addPage() {
        System.out.print("Введите заголовок страницы: ");
        String title = scanner.nextLine();
        System.out.print("Введите содержимое страницы: ");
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

    private static void listPages() {
        System.out.println("Список страниц:");
        for (int i = 0; i < pages.size(); i++) {
            System.out.println((i + 1) + ". " + pages.get(i).title);
        }
    }
}