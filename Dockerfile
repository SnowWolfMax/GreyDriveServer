FROM eclipse-temurin:21-jre
WORKDIR /opt/greydrive
COPY target/GreyDrive.jar ./GreyDrive.jar
COPY start.sh ./start.sh
EXPOSE 20020
VOLUME ["/opt/greydrive/data", "/opt/greydrive/config"]
ENTRYPOINT ["java", "-Xms64m", "-Xmx512m", "-Xss512k", "-jar", "GreyDrive.jar"]
