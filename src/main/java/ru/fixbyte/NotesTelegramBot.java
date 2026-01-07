package ru.fixbyte;

import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots. meta.TelegramBotsApi;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org. telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects. replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta. api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org. telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons. KeyboardRow;
import org. telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

import java.io. IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file. Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time. format.DateTimeFormatter;
import java.util.*;
import java. util.concurrent.ConcurrentHashMap;
import java.util. stream.Collectors;
import java.util.stream.Stream;

public class NotesTelegramBot extends TelegramLongPollingBot {

    private static final String BOT_TOKEN = "8555422504:AAFyCEwiz3VqapuFfo5xBJwCRvq-JEdSa_8";
    private static final String BOT_USERNAME = "NotesFixBot";


    private static final String NOTES_DIR = "notes";
    private static final String DIARY_DIR = "diary";

    private final Map<Long, Category> userCategories = new ConcurrentHashMap<>();
    private final Map<Long, UserState> userStates = new ConcurrentHashMap<>();

    enum UserState {
        NORMAL,
        VIEWING_NOTES,
        VIEWING_DIARY
    }

    enum Category {
        NOTE("📝", "Заметка", NOTES_DIR, "note"),
        DIARY("📔", "Дневник", DIARY_DIR, "diary");

        final String emoji;
        final String name;
        final String directory;
        final String prefix;

        Category(String emoji, String name, String directory, String prefix) {
            this.emoji = emoji;
            this.name = name;
            this.directory = directory;
            this.prefix = prefix;
        }
    }

    public NotesTelegramBot() {
        super(BOT_TOKEN);
        initializeDirectories();
    }

    private void initializeDirectories() {
        try {
            Files.createDirectories(Paths.get(NOTES_DIR));
            Files.createDirectories(Paths.get(DIARY_DIR));
            System.out.println("✅ Папки " + NOTES_DIR + " и " + DIARY_DIR + " созданы");
        } catch (IOException e) {
            System. err.println("❌ Ошибка при создании папок: " + e.getMessage());
        }
    }

    private void ensureUserDirectory(Long userId, Category category) throws IOException {
        Path userDir = Paths.get(category.directory, userId.toString());
        Files.createDirectories(userDir);
    }

    @Override
    public String getBotUsername() {
        return BOT_USERNAME;
    }

    @Override
    public void onUpdateReceived(Update update) {
        if (update.hasMessage() && update.getMessage().hasText()) {
            handleMessage(update);
        } else if (update. hasCallbackQuery()) {
            handleCallbackQuery(update);
        }
    }

    private void handleMessage(Update update) {
        var message = update.getMessage();
        var chatId = message.getChatId();
        var userId = message.getFrom().getId();
        var text = message.getText();

        System.out.println("📨 Получено от " + userId + ": " + text);

        try {
            UserState state = userStates.getOrDefault(userId, UserState. NORMAL);

            switch (text) {
                case "/start" -> handleStart(chatId, message. getFrom().getFirstName());
                case "/help" -> handleHelp(chatId);
                case "/stats" -> handleStats(chatId, userId);
                case "📝 Заметка" -> handleCategorySelect(chatId, userId, Category. NOTE);
                case "📔 Дневник" -> handleCategorySelect(chatId, userId, Category.DIARY);
                case "📊 Статистика" -> handleStats(chatId, userId);
                case "ℹ️ Помощь" -> handleHelp(chatId);
                case "📄 Мои заметки" -> handleViewNotes(chatId, userId);
                case "📖 Мой дневник" -> handleViewDiary(chatId, userId);
                case "📋 Последние 5" -> handleViewRecent(chatId, userId, 5);
                case "🗑️ Удалить запись" -> handleDeleteMenu(chatId, userId);
                default -> handleTextMessage(chatId, userId, message.getFrom().getFirstName(), text);
            }
        } catch (Exception e) {
            System.err.println("❌ Ошибка обработки:  " + e.getMessage());
            e.printStackTrace();
            try {
                sendMessage(chatId, "❌ Произошла ошибка.  Попробуйте еще раз.");
            } catch (TelegramApiException ex) {
                ex.printStackTrace();
            }
        }
    }

    private void handleCallbackQuery(Update update) {
        var callbackQuery = update.getCallbackQuery();
        var chatId = callbackQuery.getMessage().getChatId();
        var userId = callbackQuery. getFrom().getId();
        var data = callbackQuery.getData();

        System.out.println("🔘 Callback от " + userId + ": " + data);

        try {
            if (data.startsWith("view_")) {
                String[] parts = data.split("_");
                String category = parts[1];
                String filename = data.substring(("view_" + category + "_").length());
                handleViewFile(chatId, userId, category, filename);
            } else if (data.startsWith("delete_")) {
                String[] parts = data.split("_", 3);
                String category = parts[1];
                String filename = parts[2];
                handleDeleteFile(chatId, userId, category, filename);
            } else if (data.equals("back_to_menu")) {
                sendMessage(chatId, "◀️ Главное меню");
            }
        } catch (Exception e) {
            System.err.println("❌ Ошибка обработки callback: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void handleStart(Long chatId, String firstName) throws TelegramApiException {
        var text = String.format("""
            Привет, %s\\!  👋
            
            Я бот для сохранения заметок и ведения дневника\\.
            
            🌟 *Возможности:*
            • 📝 Создание заметок и записей в дневнике
            • 📄 Просмотр всех записей
            • 📋 Быстрый доступ к последним записям
            • 🗑️ Удаление записей
            • 📊 Статистика
            
            Выберите действие на клавиатуре ниже\\! 
            """, escapeMarkdown(firstName));

        sendMarkdownMessage(chatId, text);
    }

    private void handleHelp(Long chatId) throws TelegramApiException {
        var text = """
            📖 *Инструкция по использованию: *
            
            *📝 Создание: *
            1\\. Выберите категорию \\(Заметка или Дневник\\)
            2\\. Отправьте текст вашей записи
            
            *📄 Просмотр:*
            • Мои заметки \\- все заметки
            • Мой дневник \\- все записи дневника
            • Последние 5 \\- свежие записи
            
            *🗑️ Удаление:*
            Нажмите "Удалить запись" и выберите файл
            
            *📊 Статистика:*
            Показывает количество ваших записей
            
            *Команды:*
            /start \\- начать работу
            /help \\- эта справка
            /stats \\- статистика
            """;

        sendMarkdownMessage(chatId, text);
    }

    private void handleCategorySelect(Long chatId, Long userId, Category category) throws TelegramApiException {
        userCategories.put(userId, category);
        userStates.put(userId, UserState.NORMAL);

        var text = String.format("""
            ✅ Выбрана категория: *%s*
            Теперь отправьте текст вашей записи\\.
            """, escapeMarkdown(category.name));

        sendMarkdownMessage(chatId, text);
    }

    private void handleStats(Long chatId, Long userId) throws TelegramApiException {
        long notesCount = countUserFiles(userId, Category.NOTE);
        long diaryCount = countUserFiles(userId, Category.DIARY);
        long total = notesCount + diaryCount;

        var text = String. format("""
            📊 *Ваша статистика:*
            
            📝 Заметок: %d
            📔 Записей в дневнике: %d
            📦 Всего записей: %d
            """, notesCount, diaryCount, total);

        sendMarkdownMessage(chatId, text);
    }

    private void handleViewNotes(Long chatId, Long userId) throws TelegramApiException {
        userStates.put(userId, UserState.VIEWING_NOTES);
        showFileList(chatId, userId, Category.NOTE, "📝 Ваши заметки:");
    }

    private void handleViewDiary(Long chatId, Long userId) throws TelegramApiException {
        userStates. put(userId, UserState. VIEWING_DIARY);
        showFileList(chatId, userId, Category.DIARY, "📔 Ваш дневник:");
    }

    private void handleViewRecent(Long chatId, Long userId, int count) throws TelegramApiException {
        List<FileInfo> allFiles = new ArrayList<>();

        allFiles.addAll(getFileList(userId, Category.NOTE));
        allFiles.addAll(getFileList(userId, Category.DIARY));

        if (allFiles.isEmpty()) {
            sendMessage(chatId, "❌ У вас пока нет записей");
            return;
        }

        allFiles.sort((a, b) -> b.modified.compareTo(a.modified));
        List<FileInfo> recentFiles = allFiles.stream().limit(count).toList();

        StringBuilder text = new StringBuilder();
        text.append(String.format("📋 *Последние %d записей:*\n\n", Math.min(count, allFiles.size())));

        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> keyboard = new ArrayList<>();

        int index = 1;
        for (FileInfo fileInfo : recentFiles) {
            String displayName = fileInfo.filename.replace(".txt", "");
            String escapedName = escapeMarkdown(displayName);
            text.append(String.format("%d\\. %s `%s`\n",
                    index,
                    fileInfo.category.emoji,
                    escapedName));

            List<InlineKeyboardButton> row = new ArrayList<>();
            InlineKeyboardButton viewBtn = new InlineKeyboardButton("👁️ " + index);
            viewBtn.setCallbackData(String.format("view_%s_%s", fileInfo.category.prefix, fileInfo.filename));
            row.add(viewBtn);

            InlineKeyboardButton deleteBtn = new InlineKeyboardButton("🗑️ " + index);
            deleteBtn.setCallbackData(String.format("delete_%s_%s", fileInfo. category.prefix, fileInfo.filename));
            row.add(deleteBtn);

            keyboard.add(row);
            index++;
        }

        markup.setKeyboard(keyboard);

        SendMessage message = SendMessage. builder()
                .chatId(chatId.toString())
                .text(text.toString())
                .parseMode("MarkdownV2")
                .replyMarkup(markup)
                .build();

        execute(message);
    }

    private void handleDeleteMenu(Long chatId, Long userId) throws TelegramApiException {
        List<FileInfo> allFiles = new ArrayList<>();
        allFiles.addAll(getFileList(userId, Category.NOTE));
        allFiles.addAll(getFileList(userId, Category. DIARY));

        if (allFiles.isEmpty()) {
            sendMessage(chatId, "❌ У вас пока нет записей для удаления");
            return;
        }

        allFiles. sort((a, b) -> b.modified.compareTo(a. modified));

        StringBuilder text = new StringBuilder();
        text.append("*🗑️ Удаление записей*\n\n");
        text.append("Выберите запись для удаления:\n\n");

        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> keyboard = new ArrayList<>();

        int index = 1;
        for (FileInfo fileInfo : allFiles. stream().limit(10).toList()) {
            String displayName = fileInfo.filename. replace(".txt", "");
            String escapedName = escapeMarkdown(displayName);
            text.append(String.format("%d\\. %s `%s`\n",
                    index,
                    fileInfo.category. emoji,
                    escapedName));

            List<InlineKeyboardButton> row = new ArrayList<>();
            InlineKeyboardButton deleteBtn = new InlineKeyboardButton("🗑️ Удалить " + index);
            deleteBtn. setCallbackData(String.format("delete_%s_%s", fileInfo.category.prefix, fileInfo.filename));
            row.add(deleteBtn);

            keyboard. add(row);
            index++;
        }

        markup.setKeyboard(keyboard);

        SendMessage message = SendMessage.builder()
                .chatId(chatId.toString())
                .text(text.toString())
                .parseMode("MarkdownV2")
                .replyMarkup(markup)
                .build();

        execute(message);
    }

    private void showFileList(Long chatId, Long userId, Category category, String title) throws TelegramApiException {
        List<FileInfo> files = getFileList(userId, category);

        if (files.isEmpty()) {
            sendMessage(chatId, "❌ У вас пока нет записей в этой категории");
            return;
        }

        files.sort((a, b) -> b.modified.compareTo(a.modified));

        StringBuilder text = new StringBuilder();
        text.append("*").append(escapeMarkdown(title)).append("*\n\n");
        text.append(String.format("Всего записей: %d\n\n", files.size()));

        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> keyboard = new ArrayList<>();

        int index = 1;
        for (FileInfo fileInfo : files) {
            String displayName = fileInfo.filename.replace(".txt", "");
            String escapedName = escapeMarkdown(displayName);
            text.append(String.format("%d\\. `%s`\n", index, escapedName));

            List<InlineKeyboardButton> row = new ArrayList<>();

            InlineKeyboardButton viewBtn = new InlineKeyboardButton("👁️ " + index);
            viewBtn.setCallbackData(String.format("view_%s_%s", category.prefix, fileInfo.filename));
            row.add(viewBtn);

            InlineKeyboardButton deleteBtn = new InlineKeyboardButton("🗑️ " + index);
            deleteBtn. setCallbackData(String.format("delete_%s_%s", category.prefix, fileInfo.filename));
            row.add(deleteBtn);

            keyboard.add(row);
            index++;
        }

        markup.setKeyboard(keyboard);

        SendMessage message = SendMessage.builder()
                .chatId(chatId.toString())
                .text(text.toString())
                .parseMode("MarkdownV2")
                .replyMarkup(markup)
                .build();

        execute(message);
    }

    private void handleViewFile(Long chatId, Long userId, String categoryStr, String filename) throws TelegramApiException {
        Category category = categoryStr.equals("note") ? Category.NOTE : Category.DIARY;
        Path userDir = Paths.get(category.directory, userId.toString());
        Path filepath = userDir.resolve(filename);

        try {
            if (! Files.exists(filepath)) {
                sendMessage(chatId, "❌ Файл не найден");
                return;
            }

            String content = Files.readString(filepath);

            if (content.length() > 4000) {
                content = content.substring(0, 4000) + "\n\n...  (текст обрезан)";
            }

            SendMessage message = SendMessage.builder()
                    .chatId(chatId.toString())
                    .text(content)
                    .replyMarkup(getMainKeyboard())
                    .build();

            execute(message);

        } catch (IOException e) {
            System.err.println("❌ Ошибка чтения файла: " + e.getMessage());
            sendMessage(chatId, "❌ Ошибка при чтении файла");
        }
    }

    private void handleDeleteFile(Long chatId, Long userId, String categoryStr, String filename) throws TelegramApiException {
        Category category = categoryStr.equals("note") ? Category.NOTE : Category.DIARY;
        Path userDir = Paths. get(category.directory, userId. toString());
        Path filepath = userDir.resolve(filename);

        try {
            if (Files.deleteIfExists(filepath)) {
                sendMessage(chatId, "✅ Запись успешно удалена:  " + filename. replace(".txt", ""));
            } else {
                sendMessage(chatId, "❌ Файл не найден");
            }
        } catch (IOException e) {
            System.err. println("❌ Ошибка удаления файла:  " + e.getMessage());
            sendMessage(chatId, "❌ Ошибка при удалении файла");
        }
    }

    private List<FileInfo> getFileList(Long userId, Category category) {
        Path userDir = Paths.get(category.directory, userId.toString());

        if (!Files.exists(userDir)) {
            return new ArrayList<>();
        }

        try (Stream<Path> files = Files.list(userDir)) {
            return files
                    .filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".txt"))
                    .map(path -> {
                        try {
                            return new FileInfo(
                                    path.getFileName().toString(),
                                    Files.getLastModifiedTime(path).toInstant(),
                                    category
                            );
                        } catch (IOException e) {
                            return null;
                        }
                    })
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
        } catch (IOException e) {
            System.err.println("❌ Ошибка получения списка файлов: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    private long countUserFiles(Long userId, Category category) {
        return getFileList(userId, category).size();
    }

    private int getNextFileNumber(Long userId, Category category, String dateStr) {
        Path userDir = Paths.get(category.directory, userId.toString());

        if (!Files.exists(userDir)) {
            return 1;
        }

        String pattern = dateStr + "_";
        int maxNumber = 0;

        try (Stream<Path> files = Files.list(userDir)) {
            maxNumber = files
                    .filter(Files::isRegularFile)
                    .map(Path::getFileName)
                    .map(Path::toString)
                    .filter(name -> name.startsWith(pattern))
                    .map(name -> {
                        String numberPart = name.replace(pattern, "").replace(".txt", "");
                        try {
                            return Integer.parseInt(numberPart);
                        } catch (NumberFormatException e) {
                            return 0;
                        }
                    })
                    .max(Integer::compareTo)
                    .orElse(0);
        } catch (IOException e) {
            System. err.println("❌ Ошибка получения номера файла: " + e. getMessage());
        }

        return maxNumber + 1;
    }

    private void handleTextMessage(Long chatId, Long userId, String firstName, String text)
            throws TelegramApiException {

        Category category = userCategories.getOrDefault(userId, Category.NOTE);

        try {
            ensureUserDirectory(userId, category);

            String dateStr = LocalDate.now().format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
            int fileNumber = getNextFileNumber(userId, category, dateStr);
            String filename = String.format("%s_%d.txt", dateStr, fileNumber);
            Path userDir = Paths.get(category.directory, userId.toString());
            Path filepath = userDir.resolve(filename);

            String fileContent = String.format("""
                Пользователь:  %s (ID: %d)
                Категория: %s
                Дата и время: %s
                Номер записи за день: #%d
                --------------------------------------------------
                
                %s
                """,
                    firstName,
                    userId,
                    category. name,
                    LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd. MM.yyyy HH:mm:ss")),
                    fileNumber,
                    text
            );

            Files.writeString(filepath, fileContent);

            var response = String.format("""
                %s *%s сохранена\\!*
                
                📁 Файл: `%s`
                📂 Папка: `%s/%d/`
                📅 Дата: %s
                🔢 Номер за день: \\#%d
                📝 Символов: %d
                """,
                    category.emoji,
                    escapeMarkdown(category.name),
                    escapeMarkdown(filename),
                    category.directory,
                    userId,
                    LocalDate.now().format(DateTimeFormatter.ofPattern("dd\\.MM\\.yyyy")),
                    fileNumber,
                    text. length()
            );

            sendMarkdownMessage(chatId, response);
            System.out.println("✅ Сохранен файл: " + filepath);

        } catch (IOException e) {
            System.err. println("❌ Ошибка сохранения:  " + e.getMessage());
            e.printStackTrace();
            sendMessage(chatId, "❌ Ошибка при сохранении файла.  Попробуйте еще раз.");
        }
    }

    /**
     * Экранирует специальные символы для MarkdownV2
     */
    private String escapeMarkdown(String text) {
        if (text == null) return "";
        return text
                .replace("_", "\\_")
                .replace("*", "\\*")
                .replace("[", "\\[")
                .replace("]", "\\]")
                .replace("(", "\\(")
                .replace(")", "\\)")
                .replace("~", "\\~")
                .replace("`", "\\`")
                .replace(">", "\\>")
                .replace("#", "\\#")
                .replace("+", "\\+")
                .replace("-", "\\-")
                .replace("=", "\\=")
                .replace("|", "\\|")
                .replace("{", "\\{")
                .replace("}", "\\}")
                .replace(".", "\\.")
                .replace("!", "\\!");
    }

    private void sendMessage(Long chatId, String text) throws TelegramApiException {
        SendMessage message = SendMessage. builder()
                .chatId(chatId.toString())
                .text(text)
                .replyMarkup(getMainKeyboard())
                .build();

        execute(message);
    }

    private void sendMarkdownMessage(Long chatId, String text) throws TelegramApiException {
        SendMessage message = SendMessage.builder()
                .chatId(chatId.toString())
                .text(text)
                .parseMode("MarkdownV2")
                .replyMarkup(getMainKeyboard())
                .build();

        execute(message);
    }

    private ReplyKeyboardMarkup getMainKeyboard() {
        List<KeyboardRow> keyboard = new ArrayList<>();

        KeyboardRow row1 = new KeyboardRow();
        row1.add(new KeyboardButton("📝 Заметка"));
        row1.add(new KeyboardButton("📔 Дневник"));

        KeyboardRow row2 = new KeyboardRow();
        row2.add(new KeyboardButton("📄 Мои заметки"));
        row2.add(new KeyboardButton("📖 Мой дневник"));

        KeyboardRow row3 = new KeyboardRow();
        row3.add(new KeyboardButton("📋 Последние 5"));
        row3.add(new KeyboardButton("🗑️ Удалить запись"));

        KeyboardRow row4 = new KeyboardRow();
        row4.add(new KeyboardButton("📊 Статистика"));
        row4.add(new KeyboardButton("ℹ️ Помощь"));

        keyboard.add(row1);
        keyboard.add(row2);
        keyboard.add(row3);
        keyboard.add(row4);

        return ReplyKeyboardMarkup. builder()
                .keyboard(keyboard)
                .resizeKeyboard(true)
                .build();
    }

    private static class FileInfo {
        String filename;
        java.time. Instant modified;
        Category category;

        FileInfo(String filename, java.time.Instant modified, Category category) {
            this.filename = filename;
            this.modified = modified;
            this.category = category;
        }
    }

    public static void main(String[] args) {
        try {
            TelegramBotsApi botsApi = new TelegramBotsApi(DefaultBotSession.class);
            botsApi.registerBot(new NotesTelegramBot());
            System.out.println("✅ Бот запущен успешно!");
            System.out.println("🔄 Ожидание сообщений...");
        } catch (TelegramApiException e) {
            System.err.println("❌ Ошибка запуска бота: " + e.getMessage());
            e.printStackTrace();
        }
    }
}