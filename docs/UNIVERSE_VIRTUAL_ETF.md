## Universe / Virtual ETF 확장 설계 (sectorIndustrySelections)

### 1) 목표

- 기존 전략/백테스트가 깨지지 않도록 **하위호환을 유지**하면서, 유니버스에서
  - **섹터 다중선택**
  - **섹터별 industry 다중선택**
  - **ANY(섹터 전체)**
  - **ANY일 때만 capGroup(TOP/MID/SMALL) 허용**
  을 지원한다.

### 2) 핵심 데이터 모델 (`UniverseDto` / `Universe`)

신규 저장/편집은 `sectorIndustrySelections`를 중심으로 한다.

```ts
universe: {
  mode: 'ALL' | 'SYMBOLS' | 'SECTORS' | 'INDUSTRIES';
  symbols: string[];
  sectors: string[];

  sectorIndustrySelections?: Array<{
    sector: string;
    industries: string[];                 // 'ANY' 허용, 다중 선택 가능
    capGroup?: 'TOP' | 'MID' | 'SMALL' | null;  // industries == ['ANY'] 일 때만 의미 있음
  }>;

  useVirtualEtf?: boolean;
  virtualEtf?: {
    enabled: boolean;
    basePrice: 100;
    weighting: 'EQUAL';
    constituents?: string[];
    sourceType?: 'SECTOR_ANY' | 'INDUSTRY_SINGLE' | 'INDUSTRY_MULTI' | 'SECTOR_MULTI_MIXED';
    selectionSummary?: string;
  };
}
```

### 3) 하위호환(legacy → 신규) 변환 규칙

Resolver 레이어에서 아래 우선순위로 변환한다.

1. `sectorIndustrySelections`가 존재하면 그대로 사용
2. 없고 `selectedSector`가 있으면:
   - `industries = [selectedIndustry ?? 'ANY']`
   - `capGroup = (industries == ['ANY']) ? marketCapGroup : null`
3. `sectors[]`만 있고 industry가 없으면:
   - 각 sector에 대해 `industries=['ANY']`, `capGroup=null` 블록 생성

### 4) Virtual ETF 생성 규칙 (preview와 actual 공통)

- **Case 1: sector + industries=['ANY']**
  - 섹터 전체 pool을 기반으로 구성
  - **capGroup 허용**
  - 대표 subset 정책은 허용되며, 실제 사용 종목 수를 preview에 명시

- **Case 2: sector + specific industry single**
  - 해당 industry의 종목 집합을 사용
  - **capGroup 금지**

- **Case 3: sector + specific industries multiple**
  - 선택한 industry들의 종목 합집합 (중복 ticker 제거)
  - **capGroup 금지**

- **Case 4: multi sector + mixed**
  - 블록 단위로 종목군 산출 후 전체 합집합으로 하나의 Virtual ETF 구성
  - breakdown에 섹터별 결과 포함

### 5) capGroup 규칙 (프론트+백엔드 검증)

- `industries == ['ANY']` 일 때만 `capGroup` 허용
- 구체 industry가 하나라도 있으면 `capGroup`은 `null` 처리하거나 400

### 6) Industry 카탈로그 확장 (fallback + external)

- **Fallback**: 로컬 카탈로그(상수/JSON/코드)로 sector→industry→symbols를 보장한다.
- **External(선택적)**: Finviz/html scraping 계층을 추가하되,
  - 실패 시 항상 fallback으로 돌아간다.
  - 응답 DTO에 `source='finviz' | 'fallback'`을 포함한다.

### 7) 공통화 포인트 (preview / resolver / backtest)

- `POST /api/universe/virtual-etf/preview`와 `UniverseResolverService`가
  동일한 `VirtualEtfService.preview(selections)` 규칙을 사용한다.
- Backtest 실행은 Resolver가 만든 `VirtualEtfDefinition`(constituents 등)을 기반으로
  `VirtualEtfSeriesBuilder`로 synthetic 시계열을 만들고, 엔진은 bars만 소비한다.

