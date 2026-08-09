import ReactMarkdown from 'react-markdown'
import type { Components } from 'react-markdown'
import remarkGfm from 'remark-gfm'

interface MarkdownDocumentProps {
  content: string
}

const MARKDOWN_COMPONENTS: Components = {
  a: ({ children, href }) => {
    const safeUrl = getSafeExternalUrl(href)
    if (safeUrl === null) return <span>{children}</span>

    return (
      <a href={safeUrl} rel="noopener noreferrer" target="_blank">
        {children}
      </a>
    )
  },
  img: ({ alt }) => (alt ? <span>[이미지: {alt}]</span> : null),
}

const MARKDOWN_PLUGINS = [remarkGfm]

export function MarkdownDocument({ content }: MarkdownDocumentProps) {
  return (
    <article className="ai-source-markdown">
      <ReactMarkdown components={MARKDOWN_COMPONENTS} remarkPlugins={MARKDOWN_PLUGINS}>
        {content}
      </ReactMarkdown>
    </article>
  )
}

function getSafeExternalUrl(value: string | undefined): string | null {
  if (value === undefined || value.length === 0) return null

  try {
    const url = new URL(value)
    if (url.protocol !== 'http:' && url.protocol !== 'https:') return null

    const hostname = url.hostname.toLowerCase()
    const pathname = url.pathname.toLowerCase()
    const githubHost = hostname === 'github.com' || hostname.endsWith('.github.com')
    const repositoryPath = '/golden-hamster/whatif'
    if (githubHost && (pathname === repositoryPath || pathname.startsWith(`${repositoryPath}/`))) {
      return null
    }
    return url.toString()
  } catch {
    return null
  }
}
