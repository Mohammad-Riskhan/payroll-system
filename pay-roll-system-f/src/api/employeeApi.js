import axiosClient from './axiosClient';

export const employeeApi = {
  getAll: () => axiosClient.get('/employees'),
  getById: (id) => axiosClient.get(`/employees/${id}`),
  create: (data) => axiosClient.post('/employees', data),
  update: (id, data) => axiosClient.put(`/employees/${id}`, data),
  deactivate: (id, leftDate) => axiosClient.delete(`/employees/${id}`, { params: { leftDate } }),
  reactivate: (id) => axiosClient.post(`/employees/${id}/reactivate`),
  createLogin: (id, data) => axiosClient.post(`/employees/${id}/login`, data),
  getSalaryComponents: (id) => axiosClient.get(`/employees/${id}/salary-components`),
  addSalaryComponent: (id, data) => axiosClient.post(`/employees/${id}/salary-components`, data),
  removeSalaryComponent: (componentId) => axiosClient.delete(`/employees/salary-components/${componentId}`),
};
