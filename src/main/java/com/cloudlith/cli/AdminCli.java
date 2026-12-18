package com.cloudlith.cli;

import com.cloudlith.CloudLithApplication;
import org.springframework.boot.Banner;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.Set;

/** 进程入口管理命令分发：仅当首个参数为管理命令时进入无 Web 模式。 */
public final class AdminCli {

    private static final Set<String> COMMANDS = Set.of("admin", "scrub", "backup");

    private AdminCli() {
    }

    public static boolean isCommand(String[] args) {
        return args != null && args.length > 0 && COMMANDS.contains(args[0]);
    }

    public static int run(String[] args) {
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(CloudLithApplication.class)
                .web(WebApplicationType.NONE)
                .bannerMode(Banner.Mode.OFF)
                .properties("logging.level.root=WARN")
                .run()) {
            return context.getBean(AdminCommandService.class).execute(args);
        } catch (Exception e) {
            System.err.println("[ERROR] 管理命令执行失败: " + e.getMessage());
            return 1;
        }
    }
}
