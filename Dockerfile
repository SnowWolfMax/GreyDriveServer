FROM eclipse-temurin:21-jre
WORKDIR /opt/cloudlith
COPY target/CloudLith.jar ./CloudLith.jar
COPY start.sh ./start.sh
EXPOSE 20020
VOLUME ["/opt/cloudlith/data", "/opt/cloudlith/config"]
ENTRYPOINT ["java", "-Xms64m", "-Xmx512m", "-Xss512k", "-jar", "CloudLith.jar"]
