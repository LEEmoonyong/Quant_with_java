package backtest.api.controller;

import backtest.api.dto.ModelBacktestRequestDto;
import backtest.api.dto.ModelBacktestResponseDto;
import backtest.api.service.ModelBacktestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 모델 포트폴리오 REST API.
 */
@RestController
@RequestMapping("/api")
public class ModelController {

    private final ModelBacktestService modelBacktestService;

    public ModelController(ModelBacktestService modelBacktestService) {
        this.modelBacktestService = modelBacktestService;
    }

    /**
     * POST /api/model/backtest - 모델 포트폴리오 백테스트 실행
     */
    @PostMapping("/model/backtest")
    public ResponseEntity<ModelBacktestResponseDto> backtest(@RequestBody ModelBacktestRequestDto request) {
        return ResponseEntity.ok(modelBacktestService.run(request));
    }
}
