import request from '../utils/request'

export const login = (data) => request.post('/auth/login', data)

export const getMe = () => request.get('/me')

export const listTasks = () => request.get('/tasks')

export const getTask = (id) => request.get(`/tasks/${id}`)

export const listBranchUsers = () => request.get('/tasks/branch-users')

export const listCompanies = () => request.get('/tasks/companies')

export const createTask = (formData) =>
  request.post('/tasks', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })

export const submitTask = (id, formData) =>
  request.post(`/tasks/${id}/submit`, formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })

export const getMySubmission = (id) => request.get(`/tasks/${id}/my-submission`)

export const getAssigneeSubmission = (id, assigneeId) =>
  request.get(`/tasks/${id}/submission/${assigneeId}`)

export const mergeDownload = (id, assigneeIds) =>
  request.post(`/tasks/${id}/merge`, assigneeIds, {
    responseType: 'blob'
  })

export const downloadTemplate = (id) =>
  request.get(`/tasks/${id}/template`, { responseType: 'blob' })
