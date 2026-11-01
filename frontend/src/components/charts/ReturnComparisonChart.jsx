import {
  Chart as ChartJS,
  CategoryScale,
  LinearScale,
  BarElement,
  Title,
  Tooltip,
  Legend
} from 'chart.js';
import { Bar } from 'react-chartjs-2';

ChartJS.register(
  CategoryScale,
  LinearScale,
  BarElement,
  Title,
  Tooltip,
  Legend
);

/**
 * 전략 수익률 비교 차트
 * @param {{ results: { strategyName: string, totalReturn: number }[], title?: string }} props
 */
export function ReturnComparisonChart({ results = [], title = '전략별 수익률 비교' }) {
  const data = {
    labels: results.map((r) => r.strategyName),
    datasets: [
      {
        label: '총 수익률 (%)',
        data: results.map((r) => r.totalReturn),
        backgroundColor: results.map((_, i) => {
          const colors = [
            'rgba(54, 162, 235, 0.7)',
            'rgba(255, 99, 132, 0.7)',
            'rgba(75, 192, 192, 0.7)',
            'rgba(255, 206, 86, 0.7)',
            'rgba(153, 102, 255, 0.7)'
          ];
          return colors[i % colors.length];
        }),
        borderColor: results.map((_, i) => {
          const colors = ['rgb(54, 162, 235)', 'rgb(255, 99, 132)', 'rgb(75, 192, 192)', 'rgb(255, 206, 86)', 'rgb(153, 102, 255)'];
          return colors[i % colors.length];
        }),
        borderWidth: 1
      }
    ]
  };

  const options = {
    responsive: true,
    plugins: {
      legend: { display: false },
      title: { display: true, text: title }
    },
    scales: {
      y: {
        title: { display: true, text: '수익률 (%)' },
        ticks: {
          callback: (v) => v + '%'
        }
      }
    }
  };

  return <Bar data={data} options={options} />;
}
