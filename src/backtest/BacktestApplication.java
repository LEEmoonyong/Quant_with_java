//.\mvnw.cmd spring-boot:run
//cd d:\USER\Java_backtest\frontend; 
//$env:Path += ";C:\Program Files\nodejs\"; & "C:\Program Files\nodejs\npm.cmd" install; & "C:\Program Files\nodejs\npm.cmd" run dev

package backtest;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class BacktestApplication {

    public static void main(String[] args) {
        SpringApplication.run(BacktestApplication.class, args);
    }
}

