import {
  Chart as ChartJS,
  CategoryScale,
  LinearScale,
  PointElement,
  LineElement,
  Title,
  Tooltip,
  Legend,
  Filler
} from 'chart.js';
import { Line } from 'react-chartjs-2';

ChartJS.register(
  CategoryScale,
  LinearScale,
  PointElement,
  LineElement,
  Title,
  Tooltip,
  Legend,
  Filler
);

/**
 * 자산곡선 차트
 * @param {{ equityCurve: number[], labels?: string[], title?: string }} props
 */
export function EquityCurveChart({ equityCurve = [], labels, title = '자산곡선' }) {
  const data = {
    labels: labels ?? equityCurve.map((_, i) => i.toString()),
    datasets: [
      {
        label: '자산',
        data: equityCurve,
        borderColor: 'rgb(75, 192, 192)',
        backgroundColor: 'rgba(75, 192, 192, 0.1)',
        fill: true,
        tension: 0.3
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
      x: { title: { display: true, text: '기간' } },
      y: {
        title: { display: true, text: '자산 (원)' },
        ticks: {
          callback: (value) => value?.toLocaleString?.() ?? value
        }
      }
    }
  };

  return <Line data={data} options={options} />;
}
