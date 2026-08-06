import { useQuery } from '@tanstack/react-query'
import {
  aiReportQueryKey,
  getAiReport,
  type AiReportResponse,
  type AiReportStatus,
  type SimulationPositionHistoryResponse,
} from '../api/simulationApi'
import { ApiError } from '../api/httpClient'
import { AiReportSources } from './AiReportSources'

const AI_REPORT_REFETCH_INTERVAL_MS = 3000

interface AiReportPanelProps {
  autoRefresh?: boolean
  positionHistory?: SimulationPositionHistoryResponse[]
  simulationId: number
  variant?: 'compact' | 'full'
}

export function AiReportPanel({
  autoRefresh = true,
  positionHistory = [],
  simulationId,
  variant = 'full',
}: AiReportPanelProps) {
  const reportQuery = useQuery<AiReportResponse, Error>({
    queryFn: () => getAiReport(simulationId),
    queryKey: aiReportQueryKey(simulationId),
    refetchInterval: (query) => {
      if (!autoRefresh) return false
      const report = query.state.data
      return report?.status === 'PENDING' || isNotFoundError(query.state.error)
        ? AI_REPORT_REFETCH_INTERVAL_MS
        : false
    },
    retry: false,
  })

  const report = reportQuery.data ?? null
  const isMissingReport = isNotFoundError(reportQuery.error)
  const queryErrorMessage =
    reportQuery.isError && !isMissingReport ? getErrorMessage(reportQuery.error) : null
  const displayStatus = getDisplayStatus(report, isMissingReport)

  return (
    <section className={`ai-report-panel ai-report-panel--${variant}`} aria-live="polite">
      <div className="ai-report-header">
        <div>
          <span className="label">AI Report</span>
          <h4>AI 매매 평가</h4>
        </div>
        {displayStatus !== null ? (
          <span className="ai-report-status" data-status={getStatusTone(displayStatus)}>
            {getStatusLabel(displayStatus)}
          </span>
        ) : null}
      </div>

      {reportQuery.isLoading ? <p className="ai-report-muted">AI 리포트 상태를 확인하는 중입니다.</p> : null}
      {!reportQuery.isLoading && report === null && isMissingReport ? (
        <p className="ai-report-muted">AI 리포트 요청을 확인하는 중입니다. 완료되면 자동으로 표시됩니다.</p>
      ) : null}
      {queryErrorMessage !== null ? <p className="ai-report-error" role="alert">{queryErrorMessage}</p> : null}

      {report?.status === 'COMPLETED' && report.overallAssessment !== null ? (
        variant === 'compact' ? (
          <p className="ai-report-muted">{report.overallHeadline ?? 'AI 리포트가 준비되었습니다.'}</p>
        ) : (
          <div className="ai-report-content">
            {report.overallHeadline !== null ? <p className="ai-report-headline">{report.overallHeadline}</p> : null}
            <ReportSection title="종합 평가" body={report.overallAssessment} />
            <ReportSection title="행동 패턴 분석" body={report.tradingPatternAnalysis} />

            {report.tradeEvaluations.length > 0 ? (
              <section className="ai-report-section">
                <h5>거래별 평가</h5>
                <div className="ai-trade-evaluation-list">
                  {report.tradeEvaluations.map((evaluation) => {
                    const position = positionHistory.find((item) => item.positionId === evaluation.positionId)
                    const referenceBasis = getMeaningfulText(evaluation.referenceBasis)
                    return (
                      <article className="ai-trade-evaluation" key={evaluation.positionId}>
                        <header>
                          <span>거래 {evaluation.tradeNumber}</span>
                          {position !== undefined ? (
                            <small>{position.side === 'LONG' ? '롱' : '숏'} · {formatDateTime(position.openedAt)}</small>
                          ) : null}
                        </header>
                        <strong>{evaluation.oneLineAssessment}</strong>
                        <p>{evaluation.assessment}</p>
                        {referenceBasis !== null ? (
                          <div className="ai-trade-evaluation-context">
                            <b>참고 근거</b>
                            <p>{referenceBasis}</p>
                          </div>
                        ) : null}
                        {evaluation.marketEventTitle !== null && evaluation.marketEventContext !== null ? (
                          <div className="ai-trade-evaluation-context">
                            <b>당시 시장 이벤트 · {evaluation.marketEventTitle}</b>
                            <p>{evaluation.marketEventContext}</p>
                          </div>
                        ) : null}
                      </article>
                    )
                  })}
                </div>
              </section>
            ) : null}

            <span>{formatDateTime(report.completedAt)}</span>
            <AiReportSources citations={report.citations} simulationId={simulationId} />
          </div>
        )
      ) : null}

      {report?.status === 'FAILED' ? <p className="ai-report-error" role="alert">{report.failureReason ?? 'AI 리포트 생성에 실패했습니다.'}</p> : null}
      {report?.status === 'PENDING' ? <p className="ai-report-muted">AI 리포트를 생성하고 있습니다. 완료되면 자동으로 표시됩니다.</p> : null}
    </section>
  )
}

function ReportSection({ body, title }: { body: string | null; title: string }) {
  if (body === null) return null
  return <section className="ai-report-section"><h5>{title}</h5><p>{body}</p></section>
}

function getMeaningfulText(value: string | null): string | null {
  if (value === null) return null
  const normalized = value.trim()
  return /[\p{L}\p{N}]/u.test(normalized) ? normalized : null
}

type AiReportDisplayStatus = AiReportStatus | 'WAITING'

function getDisplayStatus(report: AiReportResponse | null, isMissing: boolean): AiReportDisplayStatus | null {
  if (report !== null) return report.status
  return isMissing ? 'WAITING' : null
}

function getStatusTone(status: AiReportDisplayStatus): AiReportStatus {
  return status === 'WAITING' ? 'PENDING' : status
}

function getStatusLabel(status: AiReportDisplayStatus): string {
  if (status === 'COMPLETED') return '완료'
  if (status === 'FAILED') return '실패'
  if (status === 'WAITING') return '대기 중'
  return '생성 중'
}

function isNotFoundError(error: Error | null): boolean {
  return error instanceof ApiError && error.status === 404
}

function getErrorMessage(error: Error): string {
  return error instanceof ApiError ? error.message : error.message
}

function formatDateTime(value: string | null): string {
  if (value === null || value.length === 0) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return date.toLocaleString('ko-KR', { dateStyle: 'medium', timeStyle: 'short' })
}
