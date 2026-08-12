import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import React from 'react'
import { beforeEach, describe, expect, it } from 'vitest'
import I18nRuntime from './I18nRuntime'
import LanguageSwitcher from './LanguageSwitcher'
import { getAppLanguage, setAppLanguage } from './languageStore'

function SampleMainScreen() {
  return (
    <div id="app-root">
      <I18nRuntime />
      <header>
        <h1>Trang chủ</h1>
        <LanguageSwitcher variant="light" />
      </header>
      <main>
        <section>
          <h2>Bảng điều khiển</h2>
          <p>Danh sách học sinh</p>
          <input type="text" placeholder="Tìm kiếm..." aria-label="Tìm kiếm từ khóa" />
          <button type="button">Thêm mới</button>
          <button type="button">Hủy</button>
          <button type="button">Xác nhận</button>
        </section>
      </main>
    </div>
  )
}

describe('i18n Dynamic Language Switching Smoke Test', () => {
  beforeEach(() => {
    act(() => {
      setAppLanguage('vi')
    })
  })

  it('renders initial Vietnamese text correctly', () => {
    render(<SampleMainScreen />)
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Trang chủ')
    expect(screen.getByRole('heading', { level: 2 })).toHaveTextContent('Bảng điều khiển')
    expect(screen.getByText('Danh sách học sinh')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Thêm mới' })).toBeInTheDocument()

    const searchInput = screen.getByPlaceholderText('Tìm kiếm...')
    expect(searchInput).toBeInTheDocument()
    expect(searchInput).toHaveAttribute('aria-label', 'Tìm kiếm từ khóa')
  })

  it('dynamically switches UI text and attributes to English when language changes to en', async () => {
    const user = userEvent.setup()
    render(<SampleMainScreen />)

    const enButton = screen.getByRole('button', { name: 'EN' })
    await user.click(enButton)

    expect(getAppLanguage()).toBe('en')
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Home')
    expect(screen.getByRole('heading', { level: 2 })).toHaveTextContent('Dashboard')
    expect(screen.getByText('Student roster')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Add New' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Cancel' })).toBeInTheDocument()

    const searchInput = screen.getByPlaceholderText('Search')
    expect(searchInput).toBeInTheDocument()
  })

  it('dynamically switches UI text and attributes to Korean when language changes to ko', async () => {
    const user = userEvent.setup()
    render(<SampleMainScreen />)

    const koButton = screen.getByRole('button', { name: 'KO' })
    await user.click(koButton)

    expect(getAppLanguage()).toBe('ko')
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('홈')
    expect(screen.getByRole('heading', { level: 2 })).toHaveTextContent('대시보드')
    expect(screen.getByText('학생 명단')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '새로 추가' })).toBeInTheDocument()

    const searchInput = screen.getByPlaceholderText('검색')
    expect(searchInput).toBeInTheDocument()
  })

  it('preserves user input value while translating input placeholder on language change', async () => {
    const user = userEvent.setup()
    render(<SampleMainScreen />)

    const searchInput = screen.getByPlaceholderText('Tìm kiếm...')
    await user.type(searchInput, 'User typed search term')

    expect(searchInput).toHaveValue('User typed search term')

    // Switch to English
    const enButton = screen.getByRole('button', { name: 'EN' })
    await user.click(enButton)

    // Value typed by user must remain unchanged while placeholder is translated to Search
    expect(searchInput).toHaveValue('User typed search term')
    expect(searchInput).toHaveAttribute('placeholder', 'Search')
  })

  it('reverts back cleanly to Vietnamese when switching vi -> en -> ko -> vi', async () => {
    const user = userEvent.setup()
    render(<SampleMainScreen />)

    await user.click(screen.getByRole('button', { name: 'EN' }))
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Home')

    await user.click(screen.getByRole('button', { name: 'KO' }))
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('홈')

    await user.click(screen.getByRole('button', { name: 'VI' }))
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Trang chủ')
    expect(screen.getByPlaceholderText('Tìm kiếm...')).toBeInTheDocument()
  })

  it('does not overwrite dynamic counters that replace a loading dash', async () => {
    function CounterSample() {
      const [loading, setLoading] = React.useState(true)
      React.useEffect(() => {
        const id = window.setTimeout(() => setLoading(false), 0)
        return () => window.clearTimeout(id)
      }, [])
      return (
        <div>
          <I18nRuntime />
          <p data-testid="total">{loading ? '—' : 7}</p>
          <p data-testid="active">{loading ? '—' : 7}</p>
          <p data-testid="inactive">{loading ? '—' : 0}</p>
        </div>
      )
    }

    render(<CounterSample />)
    await act(async () => {
      await new Promise((resolve) => window.setTimeout(resolve, 20))
    })

    expect(screen.getByTestId('total')).toHaveTextContent('7')
    expect(screen.getByTestId('active')).toHaveTextContent('7')
    expect(screen.getByTestId('inactive')).toHaveTextContent('0')
  })

  it('does not overwrite dynamic select/button labels after first paint', async () => {
    function DynamicLabelSample() {
      const [label, setLabel] = React.useState('Không có booking có gói tour và ngày diễn ra')
      React.useEffect(() => {
        const id = window.setTimeout(() => {
          setLabel('Tour Bảo tàng Dân tộc học · Ngày 20/08/2026 · Đã xác nhận chuyến tham quan')
        }, 0)
        return () => window.clearTimeout(id)
      }, [])
      return (
        <div>
          <I18nRuntime />
          <button type="button" data-testid="busy">
            {label.startsWith('Tour') ? 'Làm mới' : 'Đang tải...'}
          </button>
          <p data-testid="select-label">{label}</p>
        </div>
      )
    }

    render(<DynamicLabelSample />)
    await act(async () => {
      await new Promise((resolve) => window.setTimeout(resolve, 20))
    })

    expect(screen.getByTestId('select-label')).toHaveTextContent(
      'Tour Bảo tàng Dân tộc học · Ngày 20/08/2026 · Đã xác nhận chuyến tham quan',
    )
    expect(screen.getByTestId('busy')).toHaveTextContent('Làm mới')
  })
})
