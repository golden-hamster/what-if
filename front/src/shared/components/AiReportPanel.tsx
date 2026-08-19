import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  aiReportQueryKey,
  getAiReport,
  requestAiReport,
  type AiReportGenerationState,
  type AiReportRequestResponse,
  type AiReportRequestStatus,
  type AiReportResponse,
  type AiReportStatus,
  type SimulationPositionHistoryResponse,
} from '../api/simulationApi'
import { ApiError } from '../api/httpClient'
import { AiReportSources } from './AiReportSources'

const AI_REPORT_REFETCH_INTERVAL_MS = 3000

interface AiReportPanelProps {
  initialRequestStatus?: AiReportRequestStatus
  positionHistory?: SimulationPositionHistoryResponse[]
  simulationId: number
  variant?: 'compact' | 'full'
}

export function AiReportPanel({
  initialRequestStatus,
  positionHistory = [],
  simulationId,
  variant = 'full',
}: AiReportPanelProps) {
  const queryClient = useQueryClient()
  const reportQuery = useQuery<AiReportResponse, Error>({
    queryFn: () => getAiReport(simulationId),
    queryKey: aiReportQueryKey(simulationId),
    refetchInterval: (query) => {
      if (isRetryableQueryError(query.state.error)) return 5000
      const report = query.state.data
      return report?.status === 'PENDING' ? AI_REPORT_REFETCH_INTERVAL_MS : false
    },
    retry: false,
  })
  const requestMutation = useMutation<AiReportRequestResponse, Error>({
    mutationFn: () => requestAiReport(simulationId),
    onSuccess: (response) => {
      if (response.report !== null) {
        queryClient.setQueryData(aiReportQueryKey(simulationId), response.report)
      }
    },
  })

  const report = reportQuery.data ?? null
  const isMissingReport = isNotFoundError(reportQuery.error)
  const isConnectionRecovering = isRetryableQueryError(reportQuery.error)
  const queryErrorMessage = reportQuery.isError && !isMissingReport && !isConnectionRecovering
    ? getErrorMessage(reportQuery.error)
    : null
  const requestErrorMessage = requestMutation.isError ? getErrorMessage(requestMutation.error) : null
  const isRetryAvailable = isMissingReport || report?.status === 'FAILED'
  const displayStatus = getDisplayStatus(report, isMissingReport)
  const isBusy = requestMutation.data?.requestStatus === 'REJECTED_BUSY'
    || (initialRequestStatus === 'REJECTED_BUSY' && isMissingReport)

  return (
    <section className={`ai-report-panel ai-report-panel--${variant}`} aria-live="polite">
      <div className="ai-report-header">
        <div>
          <span className="label">AI Report</span>
          <h4>AI 매매 평가</h4>
        </div>
        {displayStatus !== null ? (
          <span className="ai-report-status" data-status={getStatusTone(displayStatus)}>
            {getStatusLabel(displayStatus, report?.generationState)}
          </span>
        ) : null}
      </div>

      {reportQuery.isLoading ? <p className="ai-report-muted">AI 리포트 상태를 확인하는 중입니다.</p> : null}
      {!reportQuery.isLoading && report === null && isMissingReport && !isBusy ? (
        <p className="ai-report-muted">AI 리포트가 아직 접수되지 않았습니다.</p>
      ) : null}
      {queryErrorMessage !== null ? <p className="ai-report-error" role="alert">{queryErrorMessage}</p> : null}
      {isConnectionRecovering ? (
        <p className="ai-report-error" role="alert">
          서버 연결이 불안정합니다. 자동으로 다시 확인하고 있습니다.
        </p>
      ) : null}
      {isBusy ? (
        <p className="ai-report-error" role="alert">
          현재 AI 리포트 요청이 많습니다. 잠시 후 다시 시도해주세요.
        </p>
      ) : null}
      {requestErrorMessage !== null ? <p className="ai-report-error" role="alert">{requestErrorMessage}</p> : null}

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

      {report?.status === 'FAILED' ? (
        <p className="ai-report-error" role="alert">
          AI 리포트 생성에 실패했습니다. 잠시 후 다시 시도해주세요.
        </p>
      ) : null}
      {report?.status === 'PENDING' ? (
        <p className="ai-report-muted">{getPendingMessage(report.generationState)}</p>
      ) : null}
      {isRetryAvailable ? (
        <button
          className="ai-report-request-button"
          disabled={requestMutation.isPending}
          onClick={() => requestMutation.mutate()}
          type="button"
        >
          {getRequestButtonLabel(requestMutation.isPending, report?.status)}
        </button>
      ) : null}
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

type AiReportDisplayStatus = AiReportStatus | 'NOT_REQUESTED'

function getDisplayStatus(report: AiReportResponse | null, isMissing: boolean): AiReportDisplayStatus | null {
  if (report !== null) return report.status
  return isMissing ? 'NOT_REQUESTED' : null
}

function getStatusTone(status: AiReportDisplayStatus): AiReportStatus {
  return status === 'NOT_REQUESTED' ? 'PENDING' : status
}

function getStatusLabel(status: AiReportDisplayStatus, generationState?: AiReportGenerationState): string {
  if (status === 'COMPLETED') return '완료'
  if (status === 'FAILED') return '실패'
  if (status === 'NOT_REQUESTED') return '요청 필요'
  if (generationState === 'RETRY_WAITING') return '자동 재시도'
  if (generationState === 'QUEUED') return '접수 완료'
  return '생성 중'
}

function getPendingMessage(generationState: AiReportGenerationState): string {
  if (generationState === 'RETRY_WAITING') {
    return '일시적인 오류가 발생해 자동으로 다시 시도하고 있습니다. 잠시만 기다려주세요.'
  }
  if (generationState === 'QUEUED') {
    return 'AI 리포트 요청이 접수되었습니다. 곧 생성을 시작합니다.'
  }
  return 'AI 리포트를 생성하고 있습니다. 완료되면 자동으로 표시됩니다.'
}

function getRequestButtonLabel(isPending: boolean, reportStatus?: AiReportStatus): string {
  if (isPending) return '접수 중...'
  return reportStatus === 'FAILED' ? 'AI 리포트 다시 시도' : 'AI 리포트 생성 요청'
}

function isNotFoundError(error: Error | null): boolean {
  return error instanceof ApiError && error.status === 404
}

function isRetryableQueryError(error: Error | null): boolean {
  if (error === null || isNotFoundError(error)) return false
  return !(error instanceof ApiError) || error.status === 429 || error.status >= 500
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
