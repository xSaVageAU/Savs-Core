package savage.core.config;

import net.fabricmc.loader.api.FabricLoader;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.Constructor;
import org.yaml.snakeyaml.LoaderOptions;
import savage.core.SavsCore;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public class ConfigManager {
    private static final String CONFIG_FILENAME = "savs-core.yml";
    private final Path configPath;
    private ServerConfig config;

    public ConfigManager() {
        this.configPath = FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILENAME);
    }

    public void load() {
        if (!Files.exists(configPath)) {
            createDefault();
        }

        try (InputStream input = Files.newInputStream(configPath)) {
            LoaderOptions options = new LoaderOptions();
            Yaml yaml = new Yaml(new Constructor(ServerConfig.class, options));
            this.config = yaml.load(input);
            SavsCore.LOGGER.info("Config loaded successfully: {}", configPath);
        } catch (IOException e) {
            SavsCore.LOGGER.error("Failed to load config from {}: {}", configPath, e.getMessage());
            this.config = new ServerConfig(); // fallback to defaults
        } catch (Exception e) {
            SavsCore.LOGGER.error("Error parsing YAML config: {}", e.getMessage());
            this.config = new ServerConfig();
        }
    }

    private void createDefault() {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream(CONFIG_FILENAME)) {
            if (is == null) {
                SavsCore.LOGGER.error("Default config {} was not found in resources!", CONFIG_FILENAME);
                return;
            }
            Files.createDirectories(configPath.getParent());
            Files.copy(is, configPath);
            SavsCore.LOGGER.info("Created default config at: {}", configPath);
        } catch (IOException e) {
            SavsCore.LOGGER.error("Failed to create default config: {}", e.getMessage());
        }
    }

    public ServerConfig getConfig() {
        return config;
    }
}
