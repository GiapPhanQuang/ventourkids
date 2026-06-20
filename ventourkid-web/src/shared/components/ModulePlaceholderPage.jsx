import AppEmptyView from './AppEmptyView'
import AppPageHeader from './AppPageHeader'

function ModulePlaceholderPage({ title, description }) {
  return (
    <>
      <AppPageHeader title={title} description={description} />
      <AppEmptyView
        title={`${title} đang được hoàn thiện`}
        description="Luồng điều hướng đã sẵn sàng để kết nối với API và màn hình nghiệp vụ tương ứng."
      />
    </>
  )
}

export default ModulePlaceholderPage
