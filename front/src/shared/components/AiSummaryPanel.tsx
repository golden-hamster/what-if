import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  aiSummaryQueryKey,
  generateAiSummary,
  getAiSummary,
  type AiSummaryResponse,
  type AiSummaryStatus,
} from '../api/simulationApi'
import { ApiError } from '../api/httpClient'

interface AiSummaryPanelProps {
  simulationId: number
}

export function AiSummaryPanel({ simulationId }: AiSummaryPanelProps) {
  const queryClient = useQueryClient()
  const summaryQuery = useQuery<AiSummaryResponse, Error>({
    queryFn: () => getAiSummary(simulationId),
    queryKey: aiSummaryQueryKey(simulationId),
    retry: false,
  })
  const generateMutation = useMutation<AiSummaryResponse, Error>({
    mutationFn: () => generateAiSummary(simulationId),
    onSuccess: (response) => {
      queryClient.setQueryData(aiSummaryQueryKey(simulationId), response)
    },
  })

  const summary = generateMutation.data ?? summaryQuery.data ?? null
  const isMissingSummary = isNotFoundError(summaryQuery.error)
  const queryErrorMessage =
    summaryQuery.isError && !isMissingSummary ? getErrorMessage(summaryQuery.error) : null
  const generateErrorMessage = getNullableErrorMessage(generateMutation.error)

  function handleGenerate() {
    generateMutation.reset()
    generateMutation.mutate()
  }

  return (
    <section className="ai-summary-panel">
      <div className="ai-summary-header">
        <div>
          <span className="label">AI Report</span>
          <h4>AI 분석</h4>
        </div>
        <div className="ai-summary-actions">
          {summary !== null ? (
            <span className="ai-summary-status" data-status={summary.status}>
              {getStatusLabel(summary.status)}
            </span>
          ) : null}
          <button
            className="ai-summary-button"
            disabled={generateMutation.isPending}
            onClick={handleGenerate}
            type="button"
          >
            {getButtonLabel(summary, generateMutation.isPending)}
          </button>
        </div>
      </div>

      {summaryQuery.isLoading ? (
        <p className="ai-summary-muted">AI 분석 상태를 확인하는 중입니다.</p>
      ) : null}

      {!summaryQuery.isLoading && summary === null && isMissingSummary ? (
        <p className="ai-summary-muted">아직 생성된 AI 분석이 없습니다.</p>
      ) : null}

      {queryErrorMessage !== null ? (
        <p className="ai-summary-error" role="alert">
          {queryErrorMessage}
        </p>
      ) : null}

      {generateErrorMessage !== null ? (
        <p className="ai-summary-error" role="alert">
          {generateErrorMessage}
        </p>
      ) : null}

      {summary?.status === 'COMPLETED' && summary.summary !== null ? (
        <div className="ai-summary-content">
          <p>{summary.summary}</p>
          <span>{formatDateTime(summary.completedAt)}</span>
        </div>
      ) : null}

      {summary?.status === 'FAILED' ? (
        <p className="ai-summary-error" role="alert">
          {summary.failureReason ?? 'AI 분석 생성에 실패했습니다.'}
        </p>
      ) : null}

      {summary?.status === 'PENDING' ? (
        <p className="ai-summary-muted">AI 분석 생성이 아직 완료되지 않았습니다.</p>
      ) : null}
    </section>
  )
}

function getButtonLabel(summary: AiSummaryResponse | null, isPending: boolean): string {
  if (isPending) {
    return '분석 생성 중'
  }

  if (summary?.status === 'COMPLETED') {
    return '다시 생성'
  }

  if (summary?.status === 'FAILED') {
    return '다시 시도'
  }

  return 'AI 분석 생성'
}

function getStatusLabel(status: AiSummaryStatus): string {
  if (status === 'COMPLETED') {
    return '완료'
  }

  if (status === 'FAILED') {
    return '실패'
  }

  return '생성 중'
}

function isNotFoundError(error: Error | null): boolean {
  return error instanceof ApiError && error.status === 404
}

function getNullableErrorMessage(error: Error | null): string | null {
  return error === null ? null : getErrorMessage(error)
}

function getErrorMessage(error: Error): string {
  if (error instanceof ApiError) {
    return error.message
  }

  return error.message
}

function formatDateTime(value: string | null): string {
  if (value === null || value.length === 0) {
    return '-'
  }

  const date = new Date(value)

  if (Number.isNaN(date.getTime())) {
    return value
  }

  return date.toLocaleString('ko-KR', {
    dateStyle: 'medium',
    timeStyle: 'short',
  })
}
