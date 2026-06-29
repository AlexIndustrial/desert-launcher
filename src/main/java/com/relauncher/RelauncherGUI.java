package com.relauncher;

import javax.swing.*;
import java.awt.*;
import java.util.concurrent.CountDownLatch;

public class RelauncherGUI {

    public static String showSavedDialog(String username) {
        final CountDownLatch latch = new CountDownLatch(1);
        final String[] result = {null};

        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Desert Launcher");
            frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
            frame.setResizable(false);

            JPanel panel = new JPanel(new GridBagLayout());
            GridBagConstraints c = new GridBagConstraints();
            c.insets = new Insets(8, 12, 8, 12);
            c.fill = GridBagConstraints.HORIZONTAL;
            c.gridwidth = 1;

            JLabel label = new JLabel("Продолжить как " + username + "?", SwingConstants.CENTER);
            label.setFont(label.getFont().deriveFont(Font.BOLD, 14f));
            c.gridx = 0; c.gridy = 0; c.gridwidth = 2; c.weightx = 1;
            panel.add(label, c);
            c.gridwidth = 1;

            JButton continueBtn = new JButton("Продолжить");
            c.gridx = 0; c.gridy = 1; c.weightx = 0;
            panel.add(continueBtn, c);

            JButton newBtn = new JButton("Другой аккаунт");
            c.gridx = 1; c.gridy = 1; c.weightx = 0;
            panel.add(newBtn, c);

            JButton cancelBtn = new JButton("Отмена");
            c.gridx = 0; c.gridy = 2; c.gridwidth = 2; c.weightx = 0;
            panel.add(cancelBtn, c);
            c.gridwidth = 1;

            JLabel timerLabel = new JLabel("Автозапуск через 5...", SwingConstants.CENTER);
            timerLabel.setFont(timerLabel.getFont().deriveFont(Font.PLAIN, 11f));
            c.gridx = 0; c.gridy = 3; c.gridwidth = 2; c.weightx = 0;
            panel.add(timerLabel, c);
            c.gridwidth = 1;

            final int[] seconds = {5};
            Timer timer = new Timer(1000, null);
            timer.addActionListener(e -> {
                seconds[0]--;
                timerLabel.setText("Автозапуск через " + seconds[0] + "...");
                if (seconds[0] <= 0) {
                    timer.stop();
                    continueBtn.doClick();
                }
            });
            timer.start();

            continueBtn.addActionListener(e -> {
                timer.stop();
                result[0] = "continue";
                frame.dispose();
                latch.countDown();
            });
            newBtn.addActionListener(e -> {
                timer.stop();
                result[0] = "new";
                frame.dispose();
                latch.countDown();
            });
            cancelBtn.addActionListener(e -> {
                timer.stop();
                result[0] = "cancel";
                frame.dispose();
                latch.countDown();
            });

            frame.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosing(java.awt.event.WindowEvent e) {
                    result[0] = "cancel";
                    latch.countDown();
                }
            });

            frame.setContentPane(panel);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });

        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "cancel";
        }
        return result[0];
    }

    public static boolean showLoginDialog() {
        final CountDownLatch latch = new CountDownLatch(1);
        final boolean[] result = {false};

        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Desert Launcher");
            frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
            frame.setResizable(false);

            JPanel panel = new JPanel(new GridBagLayout());
            GridBagConstraints c = new GridBagConstraints();
            c.insets = new Insets(8, 12, 8, 12);
            c.fill = GridBagConstraints.HORIZONTAL;

            JLabel label = new JLabel("Сохранённый аккаунт не найден.", SwingConstants.CENTER);
            label.setFont(label.getFont().deriveFont(Font.BOLD, 14f));
            c.gridx = 0; c.gridy = 0; c.gridwidth = 1; c.weightx = 1;
            panel.add(label, c);

            JButton loginBtn = new JButton("Войти через браузер");
            c.gridx = 0; c.gridy = 1; c.weightx = 0;
            panel.add(loginBtn, c);

            JButton cancelBtn = new JButton("Отмена");
            c.gridx = 0; c.gridy = 2; c.weightx = 0;
            panel.add(cancelBtn, c);

            loginBtn.addActionListener(e -> {
                result[0] = true;
                frame.dispose();
                latch.countDown();
            });
            cancelBtn.addActionListener(e -> {
                result[0] = false;
                frame.dispose();
                latch.countDown();
            });

            frame.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosing(java.awt.event.WindowEvent e) {
                    result[0] = false;
                    latch.countDown();
                }
            });

            frame.setContentPane(panel);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });

        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
        return result[0];
    }
}
