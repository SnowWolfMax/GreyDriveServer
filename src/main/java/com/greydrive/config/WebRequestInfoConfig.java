package com.greydrive.config;

import com.greydrive.common.WebRequestInfo;
import org.springframework.context.annotation.Configuration;

/**
 * 将可信代理白名单注入静态工具类，供日志与限速读取真实客户端 IP。
 */
@Configuration
public class WebRequestInfoConfig {

    public WebRequestInfoConfig(GreyDriveProperties properties) {
        WebRequestInfo.configureTrustedProxies(properties.getSecurity().getTrustedProxies());
    }
}
