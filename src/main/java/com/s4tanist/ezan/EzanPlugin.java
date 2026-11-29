package com.s4tanist.ezan;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.SoundCategory;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

public class EzanPlugin extends JavaPlugin {

    private final Map<String, String> vakitler = new HashMap<>();
    private String sonOkunanVakit = "";
    private LocalDate sonGuncellemeTarihi = null;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        vakitleriGuncelle();

        // Her 20 saniyede (400 tick) bir saati ve gun degisimini kontrol et
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (!LocalDate.now().equals(sonGuncellemeTarihi)) {
                vakitleriGuncelle();
            }
            vakitKontrolEt();
        }, 40L, 400L);

        getLogger().info("EzanVakti eklentisi aktif edildi!");
    }

    private void vakitleriGuncelle() {
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                String sehir = URLEncoder.encode(getConfig().getString("sehir", "Mersin"), StandardCharsets.UTF_8);
                String ulke = URLEncoder.encode(getConfig().getString("ulke", "Turkey"), StandardCharsets.UTF_8);
                int metod = getConfig().getInt("hesaplama-metodu", 13);

                String url = "https://api.aladhan.com/v1/timingsByCity?city=" + sehir + "&country=" + ulke + "&method=" + metod;

                HttpClient client = HttpClient.newHttpClient();
                HttpRequest request = HttpRequest.newBuilder().uri(URI.create(url)).build();
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

                JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
                JsonObject timings = json.getAsJsonObject("data").getAsJsonObject("timings");

                vakitler.clear();
                String[] anahtarlar = {"Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"};
                for (String key : anahtarlar) {
                    String saat = timings.get(key).getAsString().substring(0, 5);
                    vakitler.put(key, saat);
                }

                sonGuncellemeTarihi = LocalDate.now();
                getLogger().info("Guncel ezan vakitleri cekildi: " + vakitler);

            } catch (Exception e) {
                getLogger().warning("Ezan vakitleri cekilirken hata olustu: " + e.getMessage());
            }
        });
    }

    private void vakitKontrolEt() {
        String suAnkiSaat = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));

        for (Map.Entry<String, String> entry : vakitler.entrySet()) {
            String vakitKodu = entry.getKey();
            String vakitSaati = entry.getValue();

            if (suAnkiSaat.equals(vakitSaati) && !vakitKodu.equals(sonOkunanVakit)) {
                sonOkunanVakit = vakitKodu;
                ezanOkut(vakitKodu);
                break;
            }
        }
    }

    private void ezanOkut(String vakitKodu) {
        String vakitAdi = getConfig().getString("vakit-isimleri." + vakitKodu, vakitKodu);
        String sehir = getConfig().getString("sehir", "Mersin");
        String sesAdi = getConfig().getString("ezan-sesi", "custom.ezan");
        float volume = (float) getConfig().getDouble("ses-seviyesi", 1.0);
        float pitch = (float) getConfig().getDouble("ses-tonu", 1.0);

        String title = renklendir(getConfig().getString("mesajlar.baslik", "")
                .replace("{vakit}", vakitAdi).replace("{sehir}", sehir));
        String subtitle = renklendir(getConfig().getString("mesajlar.alt-baslik", "")
                .replace("{vakit}", vakitAdi).replace("{sehir}", sehir));
        String chatMsg = renklendir(getConfig().getString("mesajlar.sohbet", "")
                .replace("{vakit}", vakitAdi).replace("{sehir}", sehir));

        for (Player player : Bukkit.getOnlinePlayers()) {
            player.sendMessage(chatMsg);
            player.sendTitle(title, subtitle, 10, 80, 20);
            player.playSound(player.getLocation(), sesAdi, SoundCategory.MASTER, volume, pitch);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("ezantest")) {
            ezanOkut("Maghrib");
            sender.sendMessage(ChatColor.GREEN + "Test ezani baslatildi!");
            return true;
        }
        return false;
    }

    private String renklendir(String metin) {
        return ChatColor.translateAlternateColorCodes('&', metin);
    }
}
