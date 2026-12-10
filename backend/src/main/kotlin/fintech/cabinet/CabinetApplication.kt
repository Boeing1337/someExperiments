package fintech.cabinet

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

/**
 * Точка входа Spring Boot приложения.
 *
 * Запуск:
 *   ./gradlew bootRun
 * или через собранный jar:
 *   java -jar build/libs/fintech-cabinet-backend.jar
 */
@SpringBootApplication
class CabinetApplication

fun main(args: Array<String>) {
    runApplication<CabinetApplication>(*args)
}
