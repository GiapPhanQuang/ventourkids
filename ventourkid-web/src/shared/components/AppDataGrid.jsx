import { DataGrid } from '@mui/x-data-grid'

function AppDataGrid({ rows = [], columns = [], ...props }) {
  return (
    <DataGrid
      autoHeight
      disableRowSelectionOnClick
      pageSizeOptions={[10, 25, 50]}
      initialState={{
        pagination: {
          paginationModel: { pageSize: 10, page: 0 },
        },
      }}
      rows={rows}
      columns={columns}
      {...props}
    />
  )
}

export default AppDataGrid
