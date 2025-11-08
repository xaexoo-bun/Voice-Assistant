import com.formdev.flatlaf.FlatDarkLaf;
import com.google.gson.*;

import javax.sound.sampled.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.text.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.geom.RoundRectangle2D;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class VoiceAssistantApp extends JFrame {
    private static final Logger LOGGER = Logger.getLogger(VoiceAssistantApp.class.getName());

    private JPanel messagesPanel;
    private JTextField inputField;
    private JButton sendButton;
    private JButton voiceButton;
    private JLabel statusLabel;

    private final GeminiClient geminiClient;
    private final GoogleSpeechRecognizer speechRecognizer;
    private final List<DialogTurn> history = new ArrayList<>();
    
    private boolean isRecording = false;

    public VoiceAssistantApp() {
        setTitle("Голосовой ассистент");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(700, 520);
        setResizable(false);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        add(createHeaderPanel(), BorderLayout.NORTH);

        JPanel mainPanel = new JPanel(new BorderLayout(10, 10));
        mainPanel.setBorder(new EmptyBorder(10, 10, 10, 10));

        messagesPanel = new JPanel();
        messagesPanel.setLayout(new BoxLayout(messagesPanel, BoxLayout.Y_AXIS));
        messagesPanel.setBackground(new Color(40, 40, 40));

        JScrollPane scrollPane = new JScrollPane(messagesPanel);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        mainPanel.add(scrollPane, BorderLayout.CENTER);

        mainPanel.add(createInputPanel(), BorderLayout.SOUTH);
        add(mainPanel);

        String geminiApiKey = getApiKeyFromSystemOrPrompt("gemini.apiKey", "Введите Gemini API Key:");
        String googleApiKey = getApiKeyFromSystemOrPrompt("google.speech.apiKey", "Введите Google Cloud API Key:");
        
        geminiClient = new GeminiClient(geminiApiKey);
        speechRecognizer = new GoogleSpeechRecognizer(googleApiKey);

        checkApiStatus();
    }

    private JPanel createHeaderPanel() {
        JPanel headerPanel = new JPanel(new BorderLayout(10, 10));
        headerPanel.setBorder(new EmptyBorder(15, 15, 15, 15));
        headerPanel.setBackground(new Color(35, 35, 35));

        JPanel leftPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        leftPanel.setOpaque(false);

        JLabel avatarLabel = new JLabel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(100, 100, 250));
                g2.fillOval(0, 0, 40, 40);
                g2.setColor(Color.WHITE);
                g2.setFont(new Font("Rubik", Font.BOLD, 18));
                FontMetrics fm = g2.getFontMetrics();
                String text = "AI";
                int x = (40 - fm.stringWidth(text)) / 2;
                int y = ((40 - fm.getHeight()) / 2) + fm.getAscent();
                g2.drawString(text, x, y);
                g2.dispose();
            }
        };
        avatarLabel.setPreferredSize(new Dimension(40, 40));

        JPanel infoPanel = new JPanel();
        infoPanel.setLayout(new BoxLayout(infoPanel, BoxLayout.Y_AXIS));
        infoPanel.setOpaque(false);

        JLabel titleLabel = new JLabel("Голосовой помощник");
        titleLabel.setFont(new Font("Rubik", Font.BOLD, 16));
        titleLabel.setForeground(new Color(230, 230, 230));

        statusLabel = new JLabel("Проверка соединения...");
        statusLabel.setFont(new Font("Rubik", Font.PLAIN, 12));
        statusLabel.setForeground(new Color(150, 150, 150));

        infoPanel.add(titleLabel);
        infoPanel.add(statusLabel);

        leftPanel.add(avatarLabel);
        leftPanel.add(infoPanel);

        headerPanel.add(leftPanel, BorderLayout.WEST);

        return headerPanel;
    }

    private JPanel createInputPanel() {
        JPanel inputPanel = new JPanel(new BorderLayout(10, 10));
        inputPanel.setOpaque(false);

        inputField = new JTextField() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getBackground());
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 20, 20));
                g2.dispose();
                super.paintComponent(g);
            }
        };
        inputField.setFont(new Font("Rubik", Font.PLAIN, 14));
        inputField.setBorder(BorderFactory.createEmptyBorder(10, 15, 10, 15));
        inputField.setOpaque(false);
        inputField.setBackground(new Color(50, 50, 50));
        inputField.setForeground(new Color(230, 230, 230));
        inputField.setCaretColor(new Color(230, 230, 230));

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        buttonPanel.setOpaque(false);

        voiceButton = createRoundedButton("🎤", new Color(220, 80, 80));
        voiceButton.setPreferredSize(new Dimension(50, 40));
        voiceButton.setToolTipText("Нажмите для записи голоса");

        sendButton = createRoundedButton("Отправить", new Color(100, 100, 250));
        sendButton.setPreferredSize(new Dimension(120, 40));

        buttonPanel.add(voiceButton);
        buttonPanel.add(sendButton);

        inputPanel.add(inputField, BorderLayout.CENTER);
        inputPanel.add(buttonPanel, BorderLayout.EAST);

        sendButton.addActionListener(this::handleSend);
        inputField.addActionListener(this::handleSend);
        voiceButton.addActionListener(this::handleVoiceInput);

        return inputPanel;
    }

    private JButton createRoundedButton(String text, Color bgColor) {
        JButton button = new JButton(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                if (getModel().isPressed()) {
                    g2.setColor(bgColor.darker());
                } else if (getModel().isRollover()) {
                    g2.setColor(bgColor.brighter());
                } else {
                    g2.setColor(bgColor);
                }

                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 20, 20));
                g2.dispose();
                super.paintComponent(g);
            }
        };

        button.setFont(new Font("Rubik", Font.BOLD, 14));
        button.setForeground(Color.WHITE);
        button.setFocusPainted(false);
        button.setBorderPainted(false);
        button.setContentAreaFilled(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        return button;
    }

    private void handleVoiceInput(ActionEvent e) {
        if (isRecording) {
            isRecording = false;
            voiceButton.setText("🎤");
            voiceButton.setEnabled(false);
            speechRecognizer.stopRecording();
        } else {
            isRecording = true;
            voiceButton.setText("⏹");
            statusLabel.setText("🔴 Говорите...");
            statusLabel.setForeground(new Color(250, 100, 100));
            
            Timer volumeTimer = new Timer(100, evt -> {
                double volume = speechRecognizer.getCurrentVolume();
                int volumePercent = (int) Math.min(100, (volume / 5000.0) * 100);
                statusLabel.setText("🔴 Громкость: " + volumePercent + "%");
            });
            volumeTimer.start();
            
            SwingWorker<String, Void> worker = new SwingWorker<>() {
                @Override
                protected String doInBackground() throws Exception {
                    return speechRecognizer.startRecording();
                }

                @Override
                protected void done() {
                    volumeTimer.stop();
                    try {
                        String recognizedText = get();
                        if (recognizedText != null && !recognizedText.isBlank()) {
                            inputField.setText(recognizedText);
                            addMessageBubble("🎤 " + recognizedText, true);
                            history.add(new DialogTurn("user", recognizedText));
                            sendToGemini(recognizedText);
                        } else {
                            JOptionPane.showMessageDialog(VoiceAssistantApp.this,
                                "Не удалось распознать речь.\n\nСоветы:\n" +
                                "- Говорите громче и четче\n" +
                                "- Уменьшите фоновый шум\n" +
                                "- Проверьте микрофон",
                                "Ошибка распознавания",
                                JOptionPane.WARNING_MESSAGE);
                        }
                    } catch (Exception ex) {
                        String errorMsg = ex.getMessage();
                        if (errorMsg.contains("API key")) {
                            errorMsg = "Неверный API ключ Google Cloud";
                        }
                        JOptionPane.showMessageDialog(VoiceAssistantApp.this,
                            "Ошибка: " + errorMsg,
                            "Ошибка распознавания речи",
                            JOptionPane.ERROR_MESSAGE);
                        LOGGER.log(Level.SEVERE, "Ошибка распознавания речи", ex);
                    } finally {
                        isRecording = false;
                        voiceButton.setText("🎤");
                        voiceButton.setEnabled(true);
                        checkApiStatus();
                    }
                }
            };
            worker.execute();
        }
    }

    private void addMessageBubble(String text, boolean isUser) {
        JPanel bubbleWrapper = new JPanel();
        bubbleWrapper.setLayout(new BoxLayout(bubbleWrapper, BoxLayout.X_AXIS));
        bubbleWrapper.setOpaque(false);
        bubbleWrapper.setBorder(new EmptyBorder(5, 10, 5, 10));

        JPanel bubble = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getBackground());
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 15, 15));
                g2.dispose();
            }
        };

        bubble.setLayout(new BorderLayout());
        bubble.setOpaque(false);
        bubble.setBackground(isUser ? new Color(100, 100, 250) : new Color(50, 50, 50));

        JComponent textComponent;
        if (isUser) {
            JTextArea textArea = new JTextArea(text);
            textArea.setEditable(false);
            textArea.setLineWrap(true);
            textArea.setWrapStyleWord(true);
            textArea.setOpaque(false);
            textArea.setFont(new Font("Rubik", Font.PLAIN, 14));
            textArea.setForeground(new Color(230, 230, 230));
            textArea.setBorder(new EmptyBorder(10, 12, 10, 12));
            textArea.setFocusable(false);
            textComponent = textArea;
        } else {
            JTextPane textPane = new JTextPane();
            textPane.setEditable(false);
            textPane.setOpaque(false);
            textPane.setBackground(new Color(0, 0, 0, 0));
            textPane.setBorder(new EmptyBorder(10, 12, 10, 12));
            textPane.setFocusable(false);
            
            applyMarkdownFormatting(textPane, text);
            textComponent = textPane;
        }

        int maxWidth = 450;
        textComponent.setSize(maxWidth, Short.MAX_VALUE);
        Dimension preferredSize = textComponent.getPreferredSize();
        
        int actualWidth = Math.min(maxWidth, Math.max(100, preferredSize.width));
        textComponent.setPreferredSize(new Dimension(actualWidth, preferredSize.height));

        bubble.add(textComponent, BorderLayout.CENTER);

        if (isUser) {
            bubbleWrapper.add(Box.createHorizontalGlue());
            bubbleWrapper.add(bubble);
        } else {
            bubbleWrapper.add(bubble);
            bubbleWrapper.add(Box.createHorizontalGlue());
        }

        bubble.setPreferredSize(new Dimension(0, 0));
        messagesPanel.add(bubbleWrapper);
        messagesPanel.revalidate();

        Timer expandTimer = new Timer(10, null);
        final Dimension targetSize = new Dimension(actualWidth + 24, preferredSize.height + 20);
        final int[] currentWidth = {0};
        final int[] currentHeight = {0};
        
        expandTimer.addActionListener(ev -> {
            currentWidth[0] = Math.min(currentWidth[0] + 25, targetSize.width);
            currentHeight[0] = Math.min(currentHeight[0] + 10, targetSize.height);
            
            bubble.setPreferredSize(new Dimension(currentWidth[0], currentHeight[0]));
            bubbleWrapper.revalidate();
            bubbleWrapper.repaint();
            
            if (currentWidth[0] >= targetSize.width && currentHeight[0] >= targetSize.height) {
                expandTimer.stop();
                bubble.setPreferredSize(null);
            }
        });
        expandTimer.start();

        SwingUtilities.invokeLater(() -> {
            JScrollBar vertical = ((JScrollPane) messagesPanel.getParent().getParent()).getVerticalScrollBar();
            vertical.setValue(vertical.getMaximum());
        });
    }

    private void applyMarkdownFormatting(JTextPane textPane, String text) {
        StyledDocument doc = textPane.getStyledDocument();
        
        Style defaultStyle = textPane.addStyle("Default", null);
        StyleConstants.setFontFamily(defaultStyle, "Rubik");
        StyleConstants.setFontSize(defaultStyle, 14);
        StyleConstants.setForeground(defaultStyle, new Color(230, 230, 230));
        
        Style boldStyle = textPane.addStyle("Bold", defaultStyle);
        StyleConstants.setBold(boldStyle, true);
        
        try {
            Pattern pattern = Pattern.compile("\\*\\*(.+?)\\*\\*|\\*(.+?)\\*");
            Matcher matcher = pattern.matcher(text);
            
            int lastIndex = 0;
            
            while (matcher.find()) {
                if (matcher.start() > lastIndex) {
                    doc.insertString(doc.getLength(), text.substring(lastIndex, matcher.start()), defaultStyle);
                }
                
                String boldText = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
                doc.insertString(doc.getLength(), boldText, boldStyle);
                
                lastIndex = matcher.end();
            }
            
            if (lastIndex < text.length()) {
                doc.insertString(doc.getLength(), text.substring(lastIndex), defaultStyle);
            }
            
        } catch (BadLocationException e) {
            LOGGER.log(Level.WARNING, "Ошибка форматирования текста", e);
        }
    }

    private void handleSend(ActionEvent e) {
        String text = inputField.getText().trim();
        if (text.isEmpty()) return;

        addMessageBubble(text, true);
        history.add(new DialogTurn("user", text));
        inputField.setText("");

        sendToGemini(text);
    }

    private void sendToGemini(String text) {
        JLabel loadingLabel = new JLabel("Ассистент печатает...");
        loadingLabel.setForeground(new Color(150, 150, 150));
        loadingLabel.setFont(new Font("Rubik", Font.ITALIC, 12));
        JPanel loadingWrapper = new JPanel(new FlowLayout(FlowLayout.LEFT));
        loadingWrapper.setOpaque(false);
        loadingWrapper.add(loadingLabel);
        messagesPanel.add(loadingWrapper);
        messagesPanel.revalidate();

        setUiEnabled(false);

        SwingWorker<String, Void> worker = new SwingWorker<>() {
            @Override
            protected String doInBackground() throws Exception {
                return geminiClient.getResponseWithRetries(history, text);
            }

            @Override
            protected void done() {
                try {
                    String reply = get();
                    messagesPanel.remove(loadingWrapper);
                    addMessageBubble(reply, false);
                    history.add(new DialogTurn("assistant", reply));
                } catch (Exception ex) {
                    messagesPanel.remove(loadingWrapper);
                    addMessageBubble("Ошибка: " + ex.getMessage(), false);
                    LOGGER.log(Level.SEVERE, "Ошибка при получении ответа", ex);
                } finally {
                    setUiEnabled(true);
                }
            }
        };
        worker.execute();
    }

    private void setUiEnabled(boolean enabled) {
        inputField.setEnabled(enabled);
        sendButton.setEnabled(enabled);
        voiceButton.setEnabled(enabled);
    }

    private void checkApiStatus() {
        new Thread(() -> {
            try {
                if (!geminiClient.hasApiKey()) {
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setText("● API ключ не настроен");
                        statusLabel.setForeground(new Color(200, 100, 100));
                    });
                    return;
                }

                String response = geminiClient.ping();
                boolean online = response != null && !response.toLowerCase().contains("ошибка");
                SwingUtilities.invokeLater(() -> {
                    if (online) {
                        statusLabel.setText("● Онлайн");
                        statusLabel.setForeground(new Color(100, 200, 100));
                    } else {
                        statusLabel.setText("● Оффлайн");
                        statusLabel.setForeground(new Color(200, 100, 100));
                    }
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("● Оффлайн");
                    statusLabel.setForeground(new Color(200, 100, 100));
                });
            }
        }).start();
    }

    private String getApiKeyFromSystemOrPrompt(String propertyName, String message) {
        String key = System.getProperty(propertyName);
        if (key != null && !key.isBlank()) return key.trim();

        return JOptionPane.showInputDialog(this, message, "API ключ", JOptionPane.PLAIN_MESSAGE);
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(new FlatDarkLaf());
        } catch (Exception e) {
            System.err.println("Не удалось применить тему FlatLaf");
        }

        SwingUtilities.invokeLater(() -> {
            VoiceAssistantApp app = new VoiceAssistantApp();
            app.setVisible(true);
        });
    }
    
    private static class DialogTurn {
        final String role;
        final String text;

        DialogTurn(String role, String text) {
            this.role = role;
            this.text = text;
        }
    }

    private static class GoogleSpeechRecognizer {
        private static final String SPEECH_API_URL = 
            "https://speech.googleapis.com/v2/speech:recognize";
        
        private final String apiKey;
        private TargetDataLine microphone;
        private volatile boolean recording = false;
        private ByteArrayOutputStream audioBuffer;
        private volatile double currentVolume = 0.0;

        public GoogleSpeechRecognizer(String apiKey) {
            this.apiKey = apiKey;
        }

        public double getCurrentVolume() {
            return currentVolume;
        }

        public String startRecording() throws Exception {
            if (apiKey == null || apiKey.isBlank()) {
                throw new IllegalStateException("Google Cloud API key not provided");
            }

            AudioFormat format = new AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                16000.0f,
                16,
                1,
                2,
                16000.0f,
                false
            );

            DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);

            if (!AudioSystem.isLineSupported(info)) {
                throw new IllegalStateException("Микрофон не поддерживается");
            }

            microphone = (TargetDataLine) AudioSystem.getLine(info);
            microphone.open(format);
            microphone.start();

            recording = true;
            audioBuffer = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];

            LOGGER.info("Начало записи аудио...");

            long startTime = System.currentTimeMillis();
            long maxDuration = 10000;
            long silenceThreshold = 1500;
            long lastSoundTime = startTime;
            double silenceLevel = 500.0;

            boolean hasSound = false;

            while (recording && (System.currentTimeMillis() - startTime) < maxDuration) {
                int numBytesRead = microphone.read(buffer, 0, buffer.length);
                if (numBytesRead > 0) {
                    double rms = calculateRMS(buffer, numBytesRead);
                    currentVolume = rms;

                    if (rms > silenceLevel) {
                        lastSoundTime = System.currentTimeMillis();
                        hasSound = true;
                    }

                    audioBuffer.write(buffer, 0, numBytesRead);

                    if (hasSound && (System.currentTimeMillis() - lastSoundTime) > silenceThreshold) {
                        LOGGER.info("Обнаружена тишина, завершение записи");
                        break;
                    }
                }
            }

            stopRecording();
            
            byte[] audioData = audioBuffer.toByteArray();
            LOGGER.info("Запись завершена. Размер аудио: " + audioData.length + " байт");

            audioData = applyNoiseReduction(audioData);

            return recognizeSpeech(audioData);
        }

        private double calculateRMS(byte[] audioData, int length) {
            long sum = 0;
            for (int i = 0; i < length - 1; i += 2) {
                short sample = (short) ((audioData[i + 1] << 8) | (audioData[i] & 0xFF));
                sum += sample * sample;
            }
            int numSamples = length / 2;
            return Math.sqrt((double) sum / numSamples);
        }

        private byte[] applyNoiseReduction(byte[] audioData) {
            if (audioData.length < 1000) return audioData;

            int noiseFrames = Math.min(16000, audioData.length / 2);
            double noiseLevel = 0;
            int count = 0;

            for (int i = 0; i < noiseFrames * 2; i += 2) {
                short sample = (short) ((audioData[i + 1] << 8) | (audioData[i] & 0xFF));
                noiseLevel += Math.abs(sample);
                count++;
            }
            noiseLevel /= count;

            double threshold = noiseLevel * 2.5;
            ByteArrayOutputStream cleaned = new ByteArrayOutputStream();

            for (int i = 0; i < audioData.length - 1; i += 2) {
                short sample = (short) ((audioData[i + 1] << 8) | (audioData[i] & 0xFF));
                
                if (Math.abs(sample) < threshold) {
                    sample = (short) (sample * 0.3);
                }

                cleaned.write(sample & 0xFF);
                cleaned.write((sample >> 8) & 0xFF);
            }

            byte[] result = cleaned.toByteArray();
            LOGGER.info("Шумоподавление: " + audioData.length + " -> " + result.length + " байт");
            return result;
        }

        public void stopRecording() {
            recording = false;
            currentVolume = 0.0;
            if (microphone != null && microphone.isOpen()) {
                microphone.stop();
                microphone.close();
            }
        }

        private String recognizeSpeech(byte[] audioData) throws Exception {
            HttpURLConnection connection = null;
            try {
                String audioBase64 = Base64.getEncoder().encodeToString(audioData);

                JsonObject request = new JsonObject();
                
                JsonObject config = new JsonObject();
                config.addProperty("encoding", "LINEAR16");
                config.addProperty("sampleRateHertz", 16000);
                config.addProperty("languageCode", "ru-RU");
                config.addProperty("enableAutomaticPunctuation", true);
                config.addProperty("model", "default");
                
                JsonArray alternativeLanguages = new JsonArray();
                alternativeLanguages.add("kk-KZ");
                alternativeLanguages.add("en-US");
                config.add("alternativeLanguageCodes", alternativeLanguages);
                
                JsonArray speechContexts = new JsonArray();
                JsonObject context = new JsonObject();
                JsonArray phrases = new JsonArray();
                phrases.add("привет");
                phrases.add("как дела");
                phrases.add("спасибо");
                phrases.add("пожалуйста");
                context.add("phrases", phrases);
                context.addProperty("boost", 5.0);
                speechContexts.add(context);
                config.add("speechContexts", speechContexts);
                
                JsonObject audio = new JsonObject();
                audio.addProperty("content", audioBase64);
                
                request.add("config", config);
                request.add("audio", audio);

                String urlString = SPEECH_API_URL + "?key=" + 
                    URLEncoder.encode(apiKey, StandardCharsets.UTF_8.name());
                URL url = new URI(urlString).toURL();
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                connection.setConnectTimeout(15_000);
                connection.setReadTimeout(30_000);
                connection.setDoOutput(true);

                Gson gson = new GsonBuilder().create();
                String jsonRequest = gson.toJson(request);

                try (OutputStream os = connection.getOutputStream()) {
                    byte[] input = jsonRequest.getBytes(StandardCharsets.UTF_8);
                    os.write(input, 0, input.length);
                }

                int responseCode = connection.getResponseCode();
                LOGGER.info("Google Speech API response code: " + responseCode);

                Reader reader;
                if (responseCode >= 200 && responseCode < 300) {
                    reader = new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8);
                } else {
                    InputStream err = connection.getErrorStream();
                    reader = new InputStreamReader(err != null ? err : 
                        new ByteArrayInputStream(new byte[0]), StandardCharsets.UTF_8);
                }

                StringBuilder response = new StringBuilder();
                try (BufferedReader br = new BufferedReader(reader)) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        response.append(line);
                    }
                }

                String responseText = response.toString();
                LOGGER.info("Google Speech API response: " + responseText);

                if (responseCode != 200) {
                    throw new RuntimeException("Google Speech API error: " + responseCode + " - " + responseText);
                }

                JsonObject jsonResponse = JsonParser.parseString(responseText).getAsJsonObject();
                
                if (jsonResponse.has("results") && jsonResponse.get("results").isJsonArray()) {
                    JsonArray results = jsonResponse.getAsJsonArray("results");
                    if (results.size() > 0) {
                        JsonObject firstResult = results.get(0).getAsJsonObject();
                        if (firstResult.has("alternatives") && 
                            firstResult.get("alternatives").isJsonArray()) {
                            JsonArray alternatives = firstResult.getAsJsonArray("alternatives");
                            if (alternatives.size() > 0) {
                                JsonObject firstAlternative = alternatives.get(0).getAsJsonObject();
                                if (firstAlternative.has("transcript")) {
                                    String transcript = firstAlternative.get("transcript").getAsString();
                                    
                                    if (firstAlternative.has("confidence")) {
                                        double confidence = firstAlternative.get("confidence").getAsDouble();
                                        LOGGER.info("Confidence: " + (confidence * 100) + "%");
                                    }
                                    
                                    return transcript;
                                }
                            }
                        }
                    }
                }

                return null;

            } finally {
                if (connection != null) connection.disconnect();
            }
        }
    }

    private static class GeminiClient {
        private static final String GEMINI_API_URL = 
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent";
        private final String apiKey;
        private final Gson gson = new GsonBuilder().create();

        GeminiClient(String apiKey) {
            this.apiKey = apiKey != null && !apiKey.isBlank() ? apiKey.trim() : null;
        }

        boolean hasApiKey() {
            return apiKey != null;
        }

        String ping() {
            if (!hasApiKey()) return null;
            try {
                return getResponseWithRetries(List.of(), "Привет");
            } catch (Exception ex) {
                return null;
            }
        }

        String getResponseWithRetries(List<DialogTurn> history, String userMessage) throws Exception {
            int attempts = 0;
            long backoff = 1000L;
            while (true) {
                attempts++;
                try {
                    return getGeminiResponse(history, userMessage);
                } catch (ApiRateLimitException ex) {
                    if (attempts >= 3) throw ex;
                    Thread.sleep(backoff);
                    backoff *= 2;
                }
            }
        }

        private String getGeminiResponse(List<DialogTurn> history, String userMessage) throws Exception {
            if (!hasApiKey()) throw new IllegalStateException("API key not provided");

            HttpURLConnection connection = null;
            try {
                String urlString = GEMINI_API_URL + "?key=" + 
                    URLEncoder.encode(apiKey, StandardCharsets.UTF_8.name());
                URL url = new URI(urlString).toURL();
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                connection.setConnectTimeout(10_000);
                connection.setReadTimeout(20_000);
                connection.setDoOutput(true);

                JsonObject requestBody = new JsonObject();
                JsonArray contentsArray = new JsonArray();
                JsonObject contentObject = new JsonObject();
                JsonArray partsArray = new JsonArray();

                StringBuilder combined = new StringBuilder();
                for (DialogTurn t : history) {
                    combined.append(t.role).append(": ").append(t.text).append("\n");
                }
                combined.append("user: ").append(userMessage);

                JsonObject textPart = new JsonObject();
                textPart.addProperty("text", combined.toString());
                partsArray.add(textPart);

                contentObject.add("parts", partsArray);
                contentsArray.add(contentObject);
                requestBody.add("contents", contentsArray);

                JsonObject generationConfig = new JsonObject();
                generationConfig.addProperty("temperature", 0.7);
                generationConfig.addProperty("maxOutputTokens", 800);
                requestBody.add("generationConfig", generationConfig);

                String jsonInputString = gson.toJson(requestBody);

                try (OutputStream os = connection.getOutputStream()) {
                    byte[] input = jsonInputString.getBytes(StandardCharsets.UTF_8);
                    os.write(input, 0, input.length);
                }

                int responseCode = connection.getResponseCode();

                Reader reader;
                if (responseCode >= 200 && responseCode < 300) {
                    reader = new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8);
                } else {
                    InputStream err = connection.getErrorStream();
                    reader = new InputStreamReader(err != null ? err : 
                        new ByteArrayInputStream(new byte[0]), StandardCharsets.UTF_8);
                }

                StringBuilder respBuilder = new StringBuilder();
                try (BufferedReader br = new BufferedReader(reader)) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        respBuilder.append(line.trim());
                    }
                }
                String respText = respBuilder.toString();

                if (responseCode == 429) {
                    throw new ApiRateLimitException("Rate limited");
                }

                JsonObject jsonResponse = JsonParser.parseString(respText).getAsJsonObject();
                String extracted = extractTextFromResponse(jsonResponse);
                
                if (extracted != null && !extracted.isBlank()) {
                    return extracted.trim();
                }

                if (jsonResponse.has("promptFeedback")) {
                    return "Сообщение заблокировано системой безопасности.";
                }

                if (responseCode >= 200 && responseCode < 300) {
                    return "Не удалось получить ответ от ИИ.";
                } else {
                    throw new RuntimeException("HTTP Error " + responseCode);
                }

            } finally {
                if (connection != null) connection.disconnect();
            }
        }

        private String extractTextFromResponse(JsonObject root) {
            try {
                if (root.has("candidates") && root.get("candidates").isJsonArray()) {
                    JsonArray candidates = root.getAsJsonArray("candidates");
                    for (JsonElement candEl : candidates) {
                        if (!candEl.isJsonObject()) continue;
                        JsonObject candidate = candEl.getAsJsonObject();
                        
                        if (candidate.has("content") && !candidate.get("content").isJsonNull()) {
                            JsonElement contentEl = candidate.get("content");
                            if (contentEl.isJsonObject()) {
                                JsonObject contentObj = contentEl.getAsJsonObject();
                                if (contentObj.has("parts") && contentObj.get("parts").isJsonArray()) {
                                    JsonArray parts = contentObj.getAsJsonArray("parts");
                                    for (JsonElement partEl : parts) {
                                        if (partEl.isJsonObject()) {
                                            JsonObject part = partEl.getAsJsonObject();
                                            if (part.has("text") && !part.get("text").isJsonNull()) {
                                                String text = part.get("text").getAsString();
                                                if (!text.isBlank()) return text;
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        
                        if (candidate.has("output") && !candidate.get("output").isJsonNull()) {
                            JsonElement outputEl = candidate.get("output");
                            if (outputEl.isJsonPrimitive()) {
                                String text = outputEl.getAsString();
                                if (!text.isBlank()) return text;
                            }
                        }
                        
                        if (candidate.has("text") && !candidate.get("text").isJsonNull()) {
                            String text = candidate.get("text").getAsString();
                            if (!text.isBlank()) return text;
                        }
                    }
                }
                
                if (root.has("content") && !root.get("content").isJsonNull()) {
                    JsonElement contentEl = root.get("content");
                    if (contentEl.isJsonPrimitive()) {
                        String text = contentEl.getAsString();
                        if (!text.isBlank()) return text;
                    }
                }
                
                if (root.has("text") && !root.get("text").isJsonNull()) {
                    String text = root.get("text").getAsString();
                    if (!text.isBlank()) return text;
                }
                
                LOGGER.warning("Не удалось извлечь текст. JSON: " + root.toString());
                
            } catch (Exception ex) {
                LOGGER.log(Level.WARNING, "Ошибка парсинга ответа: " + ex.getMessage(), ex);
            }
            return null;
        }
    }

    private static class ApiRateLimitException extends Exception {
        ApiRateLimitException(String message) { 
            super(message); 
        }
    }
}

