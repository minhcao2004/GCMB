import { normalizeSearch } from '../../../shared/utils/searchText';
import { PaginatedList } from '../../../shared/components/Pagination';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { ToastStack } from '../../../shared/components/Feedback';
import { useLocation, useNavigate } from 'react-router-dom';
import { apiErrors, authApi } from '../../auth/services/authApi';
import { bookingApi } from '../services/bookingApi';
import { checkoutApi } from '../services/checkoutApi';
import { clearBookingDraft } from '../services/bookingDraft';
import { formatVnd, toLocalDateInput } from '../data/bookingData';
import { AppShell } from './BookingManagementPage';
import BookingStayDialog from './BookingStayDialog';
import WalkInDialog from './WalkInDialog';
import { foodOrderApi } from '../../inventory/services/foodOrderApi';
import IncomingRoomOrderDialog from '../../inventory/components/IncomingRoomOrderDialog';
import ServingEmployeeSelect, { canAssignEmployee, preferredServingEmployee } from '../../inventory/components/ServingEmployeeSelect';
import '../styles/booking.css';
import '../styles/rooms.css';

function errorText(error) {
  const errors = apiErrors(error);
  return errors.form || Object.values(errors)[0] || 'Không tải được dữ liệu phòng.';
}

function clockTime(date) {
  return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`;
}

function dateTimeText(value, timezone) {
  if (!value) return '—';
  return new Intl.DateTimeFormat('vi-VN', {
    timeZone: timezone,
    day: '2-digit',
    month: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(new Date(value));
}

function timeText(value, timezone) {
  if (!value) return '—';
  return new Intl.DateTimeFormat('vi-VN', {
    timeZone: timezone,
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(new Date(value));
}

function dateInputText(value) {
  const [year, month, day] = String(value || '').split('-');
  return year && month && day ? `${day}/${month}/${year}` : 'ngày đã chọn';
}

function dateInputInZone(value, timezone) {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: timezone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(new Date(value));
  const part = (type) => parts.find((item) => item.type === type)?.value || '';
  return `${part('year')}-${part('month')}-${part('day')}`;
}

function bookingStatusText(status) {
  return (
    {
      CONFIRMED: 'Đã đặt',
      IN_HOUSE: 'Đang sử dụng',
      COMPLETED: 'Hoàn tất',
      CANCELLED: 'Đã hủy',
      DRAFT: 'Nháp',
    }[status] || status
  );
}

function floorOf(code) {
  const match = String(code || '').match(/\d/);
  return match ? match[0] : null;
}

function statusText(status) {
  return {
    occupied: 'Đang sử dụng',
    reserved: 'Đã đặt',
    vacant: 'Trống',
    maintenance: 'Bảo trì',
    inactive: 'Ngừng hoạt động',
  }[status];
}

function isOverdueRoom(room, now) {
  const plannedEnd = room?.booking?.plannedEnd ? new Date(room.booking.plannedEnd).getTime() : NaN;
  return (
    room?.status === 'occupied' &&
    room.booking?.status === 'IN_HOUSE' &&
    Number.isFinite(plannedEnd) &&
    now >= plannedEnd
  );
}

function elapsedClockText(startAt, now) {
  const startMs = startAt ? new Date(startAt).getTime() : NaN;
  const seconds = Number.isFinite(startMs) ? Math.max(0, Math.floor((now - startMs) / 1000)) : 0;
  return [Math.floor(seconds / 3600), Math.floor((seconds % 3600) / 60), seconds % 60]
    .map((part) => String(part).padStart(2, '0'))
    .join(':');
}

async function bookingsForDate(date) {
  const [daily, inHouse] = await Promise.all([
    bookingApi.listAll({ dateFrom: date, dateTo: date }),
    bookingApi.listAll({ status: 'IN_HOUSE' }),
  ]);
  return [...new Map([...daily, ...inHouse].map((booking) => [booking.id, booking])).values()];
}

export default function RoomOverviewPage() {
  const navigate = useNavigate();
  const location = useLocation();
  const [user, setUser] = useState(null);
  const [authError, setAuthError] = useState('');
  const [retry, setRetry] = useState(0);
  const [options, setOptions] = useState(null);
  const [selectedDate, setSelectedDate] = useState('');
  const [search, setSearch] = useState('');
  const [tier, setTier] = useState('all');
  const [floor, setFloor] = useState('all');
  const [status, setStatus] = useState('all');
  const [bookings, setBookings] = useState([]);
  const [inventory, setInventory] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [selectedRoomId, setSelectedRoomId] = useState(() => location.state?.roomId || '');
  const [detailOpen, setDetailOpen] = useState(true);
  const [preferredRoomId, setPreferredRoomId] = useState('');
  const [detail, setDetail] = useState(null);
  const [checkoutQuote, setCheckoutQuote] = useState(null);
  const [hourlyMetersByBookingId, setHourlyMetersByBookingId] = useState({});
  const meterDetailsRequestedRef = useRef(new Set());
  const [stayMode, setStayMode] = useState(null);
  const [walkInOpen, setWalkInOpen] = useState(false);
  const [scheduleOpen, setScheduleOpen] = useState(false);
  const scheduleDialogRef = useRef(null);
  const [orderDialogOpen, setOrderDialogOpen] = useState(false);
  const orderDialogRef = useRef(null);
  const orderRequestKey = useRef('');
  const [orderMenu, setOrderMenu] = useState([]);
  const [orderSearch, setOrderSearch] = useState('');
  const [orderCategory, setOrderCategory] = useState('all');
  const [orderEmployees, setOrderEmployees] = useState([]);
  const [orderEmployeeError, setOrderEmployeeError] = useState('');
  const employeeRequest = useRef(0);
  const [pendingRoomOrders, setPendingRoomOrders] = useState([]);
  const [incomingOrders, setIncomingOrders] = useState([]);
  const [incomingOrderNotice, setIncomingOrderNotice] = useState('');
  const [incomingOrderError, setIncomingOrderError] = useState('');
  const [checkingRoomOrders, setCheckingRoomOrders] = useState(false);
  const [roomOrderCheckError, setRoomOrderCheckError] = useState('');
  const [orderEmployeeId, setOrderEmployeeId] = useState('');
  const [orderQuantities, setOrderQuantities] = useState({});
  const [orderLoading, setOrderLoading] = useState(false);
  const [orderSubmitting, setOrderSubmitting] = useState(false);
  const [orderError, setOrderError] = useState('');
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');
  const [reload, setReload] = useState(0);
  const [now, setNow] = useState(() => Date.now());
  const knownPendingQrOrderIds = useRef(null);
  const pendingOrderPollInProgress = useRef(false);

  useEffect(() => {
    document.title = 'Phòng | GenZ Cinema & Music Box';
  }, []);
  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(timer);
  }, []);
  useEffect(() => {
    let active = true;
    authApi
      .me()
      .then((identity) => {
        if (!active) return;
        if (identity.role !== 'RECEPTIONIST') navigate(identity.destination, { replace: true });
        else {
          setUser(identity);
          setAuthError('');
        }
      })
      .catch((error) => {
        if (!active) return;
        if (error.response?.status === 401) navigate('/dang-nhap', { replace: true });
        else setAuthError(errorText(error));
      });
    return () => {
      active = false;
    };
  }, [navigate, retry]);

  useEffect(() => {
    if (!user) return undefined;
    let active = true;
    bookingApi
      .options()
      .then((value) => {
        if (active) setOptions(value);
      })
      .catch((error) => {
        if (active) setLoadError(errorText(error));
      });
    return () => {
      active = false;
    };
  }, [user]);

  const refreshOrderEmployees = useCallback(async () => {
    const request = ++employeeRequest.current;
    try {
      const employees = await foodOrderApi.servingEmployees();
      if (request === employeeRequest.current) { setOrderEmployees(employees); setOrderEmployeeError(''); }
      return employees;
    } catch {
      if (request === employeeRequest.current) { setOrderEmployees([]); setOrderEmployeeError('Chưa tải được trạng thái nhân viên. Hệ thống sẽ tự tải lại trước khi phân công.'); }
      return [];
    }
  }, []);

  useEffect(() => { if (user) refreshOrderEmployees(); }, [refreshOrderEmployees, user]);

  const refreshPendingRoomOrders = useCallback(async () => {
    if (pendingOrderPollInProgress.current) return;
    pendingOrderPollInProgress.current = true;
    try {
      const [rows] = await Promise.all([foodOrderApi.staffOrders('PENDING'), refreshOrderEmployees()]);
      const pending = rows.filter(
        (order) => order.channel === 'ROOM_QR' && order.bookingId && order.roomCode
      );
      const firstLoad = knownPendingQrOrderIds.current === null;
      let newOrders = [];
      if (firstLoad) {
        knownPendingQrOrderIds.current = new Set(pending.map((order) => order.id));
        newOrders = pending;
      } else {
        const knownIds = knownPendingQrOrderIds.current;
        newOrders = pending.filter((order) => !knownIds.has(order.id));
        pending.forEach((order) => knownIds.add(order.id));
      }

      setPendingRoomOrders(pending);
      const pendingById = new Map(pending.map((order) => [order.id, order]));
      setIncomingOrders((current) => {
        const refreshed = current
          .filter((order) => pendingById.has(order.id))
          .map((order) => pendingById.get(order.id));
        const queuedIds = new Set(refreshed.map((order) => order.id));
        return [...refreshed, ...newOrders.filter((order) => !queuedIds.has(order.id))];
      });
    } catch {
      // The next interval retries without interrupting room operations.
    } finally {
      pendingOrderPollInProgress.current = false;
    }
  }, [refreshOrderEmployees]);

  useEffect(() => {
    if (!user) return undefined;
    refreshPendingRoomOrders();
    const timer = window.setInterval(refreshPendingRoomOrders, 5000);
    return () => window.clearInterval(timer);
  }, [refreshPendingRoomOrders, user]);

  const currentMinute = Math.floor(now / 60000);
  const date = selectedDate || toLocalDateInput(new Date((currentMinute + 5) * 60000));
  // Dùng giờ hiện tại cộng 5 phút cho ngày đã chọn, thống nhất với bộ lọc không có ô giờ.
  const slot = useMemo(
    () => new Date(`${date}T${clockTime(new Date((currentMinute + 5) * 60000))}:00`),
    [date, currentMinute]
  );
  useEffect(() => {
    if (!user || Number.isNaN(slot.getTime())) return undefined;
    let active = true;
    setLoading(true);
    setLoadError('');
    Promise.all([bookingsForDate(date), bookingApi.rooms()])
      .then(([list, roomList]) => {
        if (!active) return;
        setBookings(list);
        setInventory(roomList);
      })
      .catch((error) => {
        if (active) setLoadError(errorText(error));
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [user, date, slot, reload]);

  const rooms = useMemo(() => {
    const byRoom = new Map();
    inventory.forEach((room) =>
      byRoom.set(room.id, {
        ...room,
        status:
          { AVAILABLE: 'vacant', UNDER_MAINTENANCE: 'maintenance', INACTIVE: 'inactive' }[
            room.operatingStatus
          ] || 'inactive',
      })
    );
    bookings.forEach((booking) => {
      if (!booking.roomId || !['IN_HOUSE', 'CONFIRMED'].includes(booking.status)) return;
      const overlaps =
        new Date(booking.plannedStart) <= slot && new Date(booking.plannedEnd) > slot;
      const upcoming = booking.status === 'CONFIRMED' && new Date(booking.plannedStart) > slot;
      if (!overlaps && !upcoming && booking.status !== 'IN_HOUSE') return;
      const existing = byRoom.get(booking.roomId);
      if (
        existing &&
        !['vacant', 'reserved', 'occupied'].includes(existing.status) &&
        booking.status !== 'IN_HOUSE'
      )
        return;
      if (existing?.status === 'occupied' && booking.status !== 'IN_HOUSE') return;
      if (
        existing?.status === 'reserved' &&
        booking.status === 'CONFIRMED' &&
        new Date(existing.booking.plannedStart) <= new Date(booking.plannedStart)
      )
        return;
      byRoom.set(booking.roomId, {
        id: booking.roomId,
        code: booking.roomCode,
        name: booking.roomName,
        roomTypeName: booking.roomTypeName,
        capacity:
          existing?.capacity ||
          options?.roomTypes?.find((type) => type.name === booking.roomTypeName)?.capacity,
        operatingStatus: existing?.operatingStatus,
        status: booking.status === 'IN_HOUSE' ? 'occupied' : 'reserved',
        booking,
      });
    });
    return [...byRoom.values()].sort((left, right) =>
      String(left.code).localeCompare(String(right.code), 'vi-VN', { numeric: true })
    );
  }, [inventory, bookings, slot, options]);

  useEffect(() => {
    if (!rooms.length) {
      setSelectedRoomId('');
      return;
    }
    if (preferredRoomId) {
      if (rooms.some((room) => room.id === preferredRoomId)) {
        setSelectedRoomId(preferredRoomId);
        setPreferredRoomId('');
      }
      return;
    }
    if (!rooms.some((room) => room.id === selectedRoomId))
      setSelectedRoomId((rooms.find((room) => room.status === 'occupied') || rooms[0]).id);
  }, [rooms, selectedRoomId, preferredRoomId]);

  const selected = rooms.find((room) => room.id === selectedRoomId) || null;
  const selectedBooking = selected?.booking;
  const selectedRoomBookings = useMemo(
    () =>
      bookings
        .filter((booking) => booking.roomId === selected?.id)
        .sort((left, right) => new Date(left.plannedStart) - new Date(right.plannedStart)),
    [bookings, selected?.id]
  );
  useEffect(() => {
    if (!selectedBooking) {
      setDetail(null);
      return undefined;
    }
    let active = true;
    meterDetailsRequestedRef.current.add(selectedBooking.id);
    setDetail(null);
    bookingApi
      .detail(selectedBooking.id)
      .then((value) => {
        if (!active) return;
        setDetail(value);
        setHourlyMetersByBookingId((previous) => ({
          ...previous,
          [selectedBooking.id]: value.meter || null,
        }));
      })
      .catch((error) => {
        if (active) setLoadError(errorText(error));
      });
    return () => {
      active = false;
    };
  }, [selectedBooking, reload]);

  useEffect(() => {
    bookings
      .filter((booking) => booking.status === 'IN_HOUSE' && booking.id !== selectedBooking?.id)
      .forEach((booking) => {
        if (meterDetailsRequestedRef.current.has(booking.id)) return;
        meterDetailsRequestedRef.current.add(booking.id);
        bookingApi
          .detail(booking.id)
          .then((value) => {
            setHourlyMetersByBookingId((previous) => ({
              ...previous,
              [booking.id]: value.meter || null,
            }));
          })
          .catch(() => {
            meterDetailsRequestedRef.current.delete(booking.id);
          });
      });
  }, [bookings, selectedBooking]);

  useEffect(() => {
    const dialog = scheduleDialogRef.current;
    if (!dialog) return;
    if (scheduleOpen && !dialog.open) dialog.showModal();
    if (!scheduleOpen && dialog.open) dialog.close();
  }, [scheduleOpen]);

  useEffect(() => {
    const dialog = orderDialogRef.current;
    if (!dialog) return;
    if (orderDialogOpen && !dialog.open) dialog.showModal();
    if (!orderDialogOpen && dialog.open) dialog.close();
  }, [orderDialogOpen]);

  const floors = [...new Set(rooms.map((room) => floorOf(room.code)).filter(Boolean))].sort();
  const visible = useMemo(
    () =>
      rooms.filter((room) => {
        const keyword = normalizeSearch(search);
        return (
          (floor === 'all' || floorOf(room.code) === floor) &&
          (status === 'all' || room.status === status) &&
          (tier === 'all' || room.roomTypeName === tier) &&
          (!keyword ||
            [room.code, room.name, room.booking?.contactName, room.booking?.code].some((part) =>
              normalizeSearch(part).includes(keyword)
            ))
        );
      }),
    [rooms, floor, status, tier, search]
  );
  const counts = Object.fromEntries(
    ['vacant', 'reserved', 'occupied', 'maintenance', 'inactive'].map((key) => [
      key,
      rooms.filter((room) => room.status === key).length,
    ])
  );
  const timezone = options?.timezone || 'Asia/Ho_Chi_Minh';
  const selectedDetail =
    selectedBooking && detail?.booking?.id === selectedBooking.id ? detail : null;
  const currentBooking = selectedDetail?.booking || selectedBooking || null;
  let checkoutAmountText = 'Đang tính…';
  if (checkoutQuote && checkoutQuote.bookingId === currentBooking?.id) {
    checkoutAmountText =
      checkoutQuote.amount == null ? 'Chưa tính được' : formatVnd(checkoutQuote.amount);
  }
  useEffect(() => {
    setCheckoutQuote(null);
    if (selected?.status !== 'occupied' || !selectedBooking?.id) return undefined;
    let active = true;
    let pending = false;
    const refreshQuote = async () => {
      if (pending) return;
      pending = true;
      try {
        const quote = await checkoutApi.preview(selectedBooking.id);
        if (active)
          setCheckoutQuote({
            bookingId: selectedBooking.id,
            amount: quote.remaining ?? quote.payableAmount,
          });
      } catch {
        if (active) setCheckoutQuote({ bookingId: selectedBooking.id, amount: null });
      } finally {
        pending = false;
      }
    };
    refreshQuote();
    const timer = window.setInterval(refreshQuote, 5000);
    return () => {
      active = false;
      window.clearInterval(timer);
    };
  }, [selectedBooking?.id, selected?.status, selectedDetail?.meter?.status, reload]);
  const meterForBooking = (bookingId) =>
    selectedDetail && selectedDetail.booking?.id === bookingId
      ? selectedDetail.meter
      : hourlyMetersByBookingId[bookingId];
  const selectedMeter = currentBooking ? meterForBooking(currentBooking.id) : null;
  const selectedMeterRunning = selectedMeter?.status === 'RUNNING';
  const roomIsOverdue = (room) =>
    isOverdueRoom(room, now) && meterForBooking(room?.booking?.id)?.status !== 'RUNNING';
  const overdueCount = rooms.filter(roomIsOverdue).length;
  const selectedOverdue = roomIsOverdue(selected);
  const detailReady = !selectedBooking || Boolean(selectedDetail);
  const roomBookingStart = currentBooking?.plannedStart
    ? new Date(currentBooking.plannedStart).getTime()
    : NaN;
  const roomBookingEnd = currentBooking?.plannedEnd
    ? new Date(currentBooking.plannedEnd).getTime()
    : NaN;
  // BR-155: chỉ cho nhận phòng khi booking còn hiệu lực và phòng sẵn sàng.
  const canCheckIn =
    selected?.status === 'reserved' &&
    currentBooking?.status === 'CONFIRMED' &&
    Number.isFinite(roomBookingStart) &&
    now >= roomBookingStart &&
    Number.isFinite(roomBookingEnd) &&
    now < roomBookingEnd &&
    selected?.operatingStatus === 'AVAILABLE' &&
    detailReady &&
    !busy;
  const scheduleDateLabel =
    date === dateInputInZone(now, timezone) ? 'Hôm nay' : dateInputText(date);
  const meter = selectedDetail?.meter || null;
  const activeCombo = selectedDetail?.charges?.find(
    (charge) => charge.status === 'ACTIVE' && (charge.comboId || charge.kind === 'COMBO')
  )?.description;
  const checkinMs = currentBooking?.actualCheckin
    ? new Date(currentBooking.actualCheckin).getTime()
    : NaN;
  const plannedEndMs = currentBooking?.plannedEnd
    ? new Date(currentBooking.plannedEnd).getTime()
    : NaN;
  const usageStopped =
    Number.isFinite(plannedEndMs) && now >= plannedEndMs && !selectedMeterRunning;
  const clockEndMs = Number.isFinite(plannedEndMs) ? Math.min(now, plannedEndMs) : now;
  const elapsedSeconds = Number.isFinite(checkinMs)
    ? Math.max(0, Math.floor((clockEndMs - checkinMs) / 1000))
    : null;
  const elapsedText =
    elapsedSeconds == null
      ? '—'
      : [
          Math.floor(elapsedSeconds / 3600),
          Math.floor((elapsedSeconds % 3600) / 60),
          elapsedSeconds % 60,
        ]
          .map((part) => String(part).padStart(2, '0'))
          .join(':');
  const visibleOrderMenu = useMemo(() => {
    const keyword = normalizeSearch(orderSearch);
    return orderMenu.filter(
      (item) =>
        (orderCategory === 'all' ||
          normalizeSearch(item.category) === normalizeSearch(orderCategory)) &&
        (!keyword || normalizeSearch(item.name).includes(keyword))
    );
  }, [orderMenu, orderSearch, orderCategory]);
  // BR-117: chỉ gửi món có số lượng dương; tìm kiếm/lọc không loại bỏ món đã chọn.
  const orderLines = orderMenu.filter((item) => orderQuantities[item.id] > 0);
  const orderTotal = orderLines.reduce(
    (total, item) => total + Number(item.salePrice || 0) * orderQuantities[item.id],
    0
  );
  const pendingOrdersByRoomCode = useMemo(() => {
    const counts = new Map();
    pendingRoomOrders.forEach((order) =>
      counts.set(order.roomCode, (counts.get(order.roomCode) || 0) + 1)
    );
    return counts;
  }, [pendingRoomOrders]);
  const selectedPendingOrders = selected?.code
    ? pendingRoomOrders.filter((order) => order.roomCode === selected.code)
    : [];

  const logout = async () => {
    setBusy(true);
    try {
      await authApi.logout();
      clearBookingDraft(user);
      navigate('/dang-nhap', { replace: true });
    } catch (error) {
      setLoadError(errorText(error));
    } finally {
      setBusy(false);
    }
  };

  const openRoomBookings = () => {
    if (!selected) return;
    navigate('/le-tan/bookings', { state: { bookingDate: date, search: selected.code } });
  };

  const openSelectedBooking = (booking = currentBooking) => {
    if (!booking?.id) return;
    navigate('/le-tan/bookings', { state: { bookingDate: date, bookingId: booking.id } });
  };

  const openCheckIn = () => {
    if (!canCheckIn || !currentBooking?.id) return;
    navigate(`/le-tan/bookings/${currentBooking.id}/check-in`, { state: { bookingDate: date } });
  };

  const openServiceOrder = async () => {
    if (
      selected?.status !== 'occupied' ||
      !currentBooking?.id ||
      !detailReady ||
      busy ||
      checkingRoomOrders
    )
      return;
    setCheckingRoomOrders(true);
    setRoomOrderCheckError('');
    setIncomingOrderNotice('');
    let roomOrders = [];
    try {
      const rows = await foodOrderApi.staffOrders('PENDING');
      const pending = rows.filter(
        (order) => order.channel === 'ROOM_QR' && order.bookingId && order.roomCode
      );
      roomOrders = pending.filter((order) => order.roomCode === selected.code);
      setPendingRoomOrders(pending);
    } catch (error) {
      setRoomOrderCheckError(`Chưa kiểm tra được order đang chờ: ${errorText(error)}`);
      setCheckingRoomOrders(false);
      return;
    }
    setCheckingRoomOrders(false);
    if (roomOrders.length > 0) {
      const roomOrderIds = new Set(roomOrders.map((order) => order.id));
      setIncomingOrderNotice(
        `Phòng ${selected.code} có ${roomOrders.length} order QR đang chờ. Vui lòng xử lý trước khi tạo order dịch vụ mới.`
      );
      setIncomingOrderError('');
      setIncomingOrders((current) => [
        ...roomOrders,
        ...current.filter((order) => !roomOrderIds.has(order.id)),
      ]);
      setNotice('');
      return;
    }
    orderRequestKey.current =
      window.crypto?.randomUUID?.() || `${Date.now()}-${Math.random().toString(36).slice(2)}`;
    setOrderDialogOpen(true);
    setOrderLoading(true);
    setOrderError('');
    setOrderMenu([]);
    setOrderQuantities({});
    setOrderSearch('');
    setOrderCategory('all');
    try {
      const [items, employees] = await Promise.all([
        foodOrderApi.staffMenu(),
        refreshOrderEmployees(),
      ]);
      setOrderMenu(items.filter((item) => item.available));
      setOrderEmployeeId(
        preferredServingEmployee(employees)?.id || ''
      );
    } catch (error) {
      setOrderError(errorText(error));
    } finally {
      setOrderLoading(false);
    }
  };

  const changeOrderQuantity = (itemId, amount) =>
    setOrderQuantities((current) => ({
      ...current,
      [itemId]: Math.max(0, amount),
    }));

  // Gọi món tại phòng gửi món đã chọn và nhân viên phụ trách cho booking đang sử dụng.
  const submitServiceOrder = async (event) => {
    event.preventDefault();
    if (!currentBooking?.id || !canAssignEmployee(orderEmployees, orderEmployeeId) || orderLines.length === 0 || orderSubmitting)
      return;
    setOrderSubmitting(true);
    setOrderError('');
    try {
      await foodOrderApi.addStaffOrder({
        bookingId: currentBooking.id,
        assignedEmployeeId: orderEmployeeId,
        idempotencyKey: orderRequestKey.current,
        items: orderLines.map((item) => ({
          menuItemId: item.id,
          quantity: orderQuantities[item.id],
        })),
      });
      setOrderDialogOpen(false);
      await refreshOrderEmployees();
      setNotice('Đã ghi nhận yêu cầu món. Phí và tồn kho đã được cập nhật.');
      setReload((value) => value + 1);
    } catch (error) {
      setOrderError(errorText(error));
      await refreshOrderEmployees();
    } finally {
      setOrderSubmitting(false);
    }
  };

  const deferIncomingOrder = (orderId) => {
    setIncomingOrderError('');
    setIncomingOrderNotice('');
    setIncomingOrders((current) => current.filter((order) => order.id !== orderId));
  };

  const openSelectedRoomOrders = () => {
    if (selectedPendingOrders.length === 0) return;
    setIncomingOrderError('');
    const selectedIds = new Set(selectedPendingOrders.map((order) => order.id));
    setIncomingOrders((current) => [
      ...selectedPendingOrders,
      ...current.filter((order) => !selectedIds.has(order.id)),
    ]);
  };

  const actOnIncomingOrder = async (order, action, successMessage) => {
    setBusy(true);
    setIncomingOrderError('');
    setIncomingOrderNotice('');
    setNotice('');
    try {
      await action();
      setNotice(successMessage);
      setIncomingOrders((current) => current.filter((queued) => queued.id !== order.id));
      await refreshPendingRoomOrders();
    } catch (error) {
      setIncomingOrderError(errorText(error));
      await refreshOrderEmployees();
    } finally {
      setBusy(false);
    }
  };

  const confirmIncomingOrder = (order, assignedEmployeeId, items) =>
    actOnIncomingOrder(
      order,
      () => foodOrderApi.confirmRoomOrder(order.id, { assignedEmployeeId, items }),
      'Đã xác nhận order, ghi nhận phí và xử lý tồn kho.'
    );

  const rejectIncomingOrder = (order) =>
    actOnIncomingOrder(
      order,
      () => foodOrderApi.rejectRoomOrder(order.id),
      'Đã từ chối yêu cầu món.'
    );

  // Đổi phòng, gia hạn và bật hoặc tắt giờ lẻ gọi API tương ứng trên booking đang sử dụng.
  const saveStay = async (action, payload) => {
    if (!currentBooking) return { error: 'Chưa chọn phòng đang sử dụng.' };
    setBusy(true);
    try {
      const result =
        action === 'change'
          ? await bookingApi.changeRoom(currentBooking.id, payload)
          : action === 'extend'
            ? await bookingApi.extendStay(currentBooking.id, payload)
            : action === 'meterStart'
              ? await bookingApi.startHourlyMeter(currentBooking.id)
              : await bookingApi.stopHourlyMeter(currentBooking.id);
      if (action === 'change') setPreferredRoomId(result.booking.booking.roomId);
      if (action === 'change' || action === 'extend') setStayMode(null);
      if (action === 'meterStart' || action === 'meterStop') {
        setDetail(result);
        setHourlyMetersByBookingId((previous) => ({
          ...previous,
          [currentBooking.id]: result.meter || null,
        }));
      }
      setNotice(
        action === 'change'
          ? `Đã đổi phòng. Điều chỉnh: ${formatVnd(result.adjustmentAmount)}.`
          : action === 'extend'
            ? `Đã gia hạn. Phụ thu: ${formatVnd(result.quote.expectedAmount)}.`
            : action === 'meterStart'
              ? `Đơn giá giờ lẻ đã chốt: ${formatVnd(result.meter.hourlyPrice)}/giờ.`
              : `Phụ thu giờ lẻ đã chốt: ${formatVnd(result.meter.amount)}.`
      );
      if (action !== 'meterStart' && action !== 'meterStop') setReload((value) => value + 1);
      return {
        ok: true,
        detail: ['meterStart', 'meterStop'].includes(action) ? result : undefined,
      };
    } catch (error) {
      return { error: errorText(error) };
    } finally {
      setBusy(false);
    }
  };

  if (!user)
    return (
      <main className="booking-auth-state">
        {authError ? (
          <div className="booking-auth-message" role="alert">
            {authError}{' '}
            <button type="button" onClick={() => setRetry((value) => value + 1)}>
              Thử lại
            </button>
          </div>
        ) : (
          <p role="status">Đang kiểm tra phiên đăng nhập…</p>
        )}
      </main>
    );

  return (
    <AppShell
      user={user}
      branchName={options?.branchName}
      busy={busy}
      onLogout={logout}
      breadcrumb="Phòng"
      search={search}
      onSearchChange={setSearch}
      activeTab="rooms"
      hideSearch
    >
      <div className="booking-page-heading room-page-heading">
        <h1>Phòng</h1>
      </div>
      {roomOrderCheckError && (
        <div className="booking-inline-error" role="alert">
          {roomOrderCheckError}
          <button type="button" onClick={() => setRoomOrderCheckError('')}>
            Đóng
          </button>
        </div>
      )}
      <ToastStack notice={notice} onCloseNotice={() => setNotice('')} />
      {loadError && (
        <div className="booking-inline-error" role="alert">
          {loadError}
          <button type="button" onClick={() => setReload((value) => value + 1)}>
            Thử lại
          </button>
        </div>
      )}
      {overdueCount > 0 && (
        <section className="room-overdue-alert" role="alert">
          <span className="room-overdue-indicator" aria-hidden="true" />
          <div>
            <strong>{overdueCount} phòng đã quá giờ trả</strong>
            <p>Khách vẫn đang sử dụng. Vui lòng kiểm tra booking và hoàn tất checkout.</p>
          </div>
        </section>
      )}
      <div className={`room-layout${detailOpen ? '' : ' room-layout--compact'}`}>
        <section className="room-board" aria-label="Sơ đồ phòng">
          <div className="room-toolbar">
            <label className="room-search">
              <span className="sr-only">Tìm phòng</span>
              <input
                value={search}
                onChange={(event) => setSearch(event.target.value)}
                placeholder="Tìm phòng, booking, khách…"
              />
            </label>
            <label className="room-date">
              <span className="sr-only">Ngày xem phòng</span>
              <input
                type="date"
                value={date}
                onChange={(event) => setSelectedDate(event.target.value)}
              />
            </label>
            <label className="room-tier">
              <span className="sr-only">Hạng phòng</span>
              <select value={tier} onChange={(event) => setTier(event.target.value)}>
                <option value="all">Hạng phòng</option>
                {[...new Set(rooms.map((room) => room.roomTypeName).filter(Boolean))]
                  .sort()
                  .map((name) => (
                    <option key={name} value={name}>
                      {name}
                    </option>
                  ))}
              </select>
            </label>
          </div>

          <div className="room-board-heading">
            <h2>Sơ đồ phòng</h2>
            <span>
              Hiển thị {visible.length}/{rooms.length} phòng
            </span>
          </div>
          <div className="room-floors" role="group" aria-label="Lọc tầng">
            <button
              type="button"
              className={floor === 'all' ? 'is-active' : ''}
              onClick={() => setFloor('all')}
            >
              Tất cả
            </button>
            {floors.map((value) => (
              <button
                type="button"
                key={value}
                className={floor === value ? 'is-active' : ''}
                onClick={() => setFloor(value)}
              >
                Tầng {value}
              </button>
            ))}
          </div>
          <div className="room-status-filters" role="group" aria-label="Lọc trạng thái">
            <button
              type="button"
              className={status === 'all' ? 'is-active' : ''}
              onClick={() => setStatus('all')}
            >
              Tất cả <b>{rooms.length}</b>
            </button>
            {['vacant', 'reserved', 'occupied', 'maintenance', 'inactive'].map((key) => (
              <button
                type="button"
                key={key}
                className={`${key}${status === key ? ' is-active' : ''}`}
                onClick={() => setStatus(key)}
              >
                {statusText(key)} <b>{counts[key]}</b>
              </button>
            ))}
          </div>
          {loading ? (
            <p className="room-empty" role="status">
              Đang tải phòng…
            </p>
          ) : !visible.length ? (
            <p className="room-empty">
              {loadError
                ? 'Chưa tải được danh sách phòng. Vui lòng thử lại.'
                : 'Không có phòng phù hợp với bộ lọc này.'}
            </p>
          ) : (
            <PaginatedList as="div" pageSize={10} className="room-grid">
              {visible.map((room) => {
                const roomOverdue = roomIsOverdue(room);
                const roomMeter = meterForBooking(room.booking?.id);
                // BR-27: show each QR alert on the room code recorded with the customer's order.
                const orderCount = pendingOrdersByRoomCode.get(room.code) || 0;
                return (
                  <button
                    type="button"
                    key={room.id}
                    className={`room-card room-card-${room.status}${roomOverdue ? ' room-card-overdue' : ''}${orderCount ? ' room-card--has-orders' : ''}${selectedRoomId === room.id ? ' is-selected' : ''}`}
                    aria-pressed={selectedRoomId === room.id}
                    onClick={() => setSelectedRoomId(room.id)}
                  >
                    <strong>
                      {room.code} {room.name}
                    </strong>
                    {orderCount > 0 && (
                      <span
                        className="room-card-order-alert"
                        title={`${orderCount} order QR đang chờ xác nhận`}
                      >
                        <svg viewBox="0 0 24 24" aria-hidden="true">
                          <path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4" />
                        </svg>
                        <b>{orderCount > 9 ? '9+' : orderCount}</b>
                        <span className="sr-only">Có {orderCount} order QR chờ xác nhận</span>
                      </span>
                    )}
                    <small>
                      {room.roomTypeName || 'Phòng'}
                      {room.capacity ? ` · ${room.capacity} người` : ''}
                    </small>
                    <span>{statusText(room.status)}</span>
                    {roomMeter?.status === 'RUNNING' && (
                      <small className="room-card-meter" role="timer">
                        Giờ lẻ · {elapsedClockText(roomMeter.billedFrom, now)}
                      </small>
                    )}
                    <em>
                      {room.status === 'occupied'
                        ? `${dateTimeText(room.booking?.actualCheckin || room.booking?.plannedStart, timezone)} · ${room.booking?.contactName || room.booking?.code}`
                        : room.status === 'reserved'
                          ? `${dateTimeText(room.booking?.plannedStart, timezone)} · ${room.booking?.contactName || room.booking?.code}`
                          : room.status === 'vacant'
                            ? 'Sẵn sàng'
                            : statusText(room.status)}
                    </em>
                  </button>
                );
              })}
            </PaginatedList>
          )}
        </section>
        <aside
          className={`room-detail${detailOpen ? '' : ' room-detail--compact'}`}
          aria-label="Phòng đang chọn"
        >
          <div className="room-detail-header">
            {detailOpen && <span className="room-detail-label">Phòng đang chọn</span>}
            <button
              type="button"
              className="room-panel-toggle"
              aria-label={detailOpen ? 'Thu gọn chi tiết phòng' : 'Mở chi tiết phòng'}
              aria-expanded={detailOpen}
              aria-controls="room-detail-content"
              onClick={() => setDetailOpen((open) => !open)}
            >
              {detailOpen ? '›' : '‹'}
            </button>
          </div>
          <div id="room-detail-content" hidden={!detailOpen}>
            {selected ? (
              <>
                <h2>
                  {selected.code} · {selected.name}
                </h2>
                <span className={`room-detail-status ${selected.status}`}>
                  {statusText(selected.status)}
                </span>
                <p>
                  {selected.roomTypeName || 'Phòng'}
                  {selected.capacity ? ` · tối đa ${selected.capacity} người` : ''}
                </p>
                {currentBooking && selected.status === 'reserved' && (
                  <>
                    <h3>Thao tác</h3>
                    <button
                      type="button"
                      className="room-checkout room-booking-primary"
                      onClick={() => openSelectedBooking()}
                    >
                      Xem booking phòng này
                    </button>
                    <div className="room-booking-actions">
                      <button type="button" onClick={() => setScheduleOpen(true)}>
                        Xem lịch phòng
                      </button>
                      <button
                        type="button"
                        className="is-available"
                        disabled={!canCheckIn}
                        onClick={openCheckIn}
                      >
                        Nhận phòng
                      </button>
                    </div>
                    {!canCheckIn &&
                      currentBooking.status === 'CONFIRMED' &&
                      now < roomBookingStart && (
                        <small className="room-checkout-note">
                          Có thể nhận phòng từ {timeText(currentBooking.plannedStart, timezone)}.
                        </small>
                      )}
                  </>
                )}
                {selected.status === 'vacant' && (
                  <>
                    <h3>Thao tác</h3>
                    <button
                      type="button"
                      className="room-checkout room-open-button"
                      disabled={
                        loading || Boolean(loadError) || date !== dateInputInZone(now, timezone)
                      }
                      onClick={() => setWalkInOpen(true)}
                    >
                      Mở phòng
                    </button>
                    <small className="room-checkout-note">
                      {date === dateInputInZone(now, timezone)
                        ? 'Nhập thông tin khách và xác nhận nhận phòng.'
                        : 'Chọn ngày hôm nay để nhận khách tại quầy.'}
                    </small>
                  </>
                )}
                {/* BR-156: đổi phòng và gia hạn chỉ khả dụng khi phòng đang được sử dụng. */}
                {selected.status !== 'reserved' && selected.status !== 'vacant' && (
                  <>
                    <h3>Thao tác</h3>
                    <div className="room-actions">
                      <button
                        type="button"
                        className="is-available"
                        disabled={
                          selected.status !== 'occupied' ||
                          !currentBooking?.id ||
                          !detailReady ||
                          busy ||
                          checkingRoomOrders
                        }
                        onClick={openServiceOrder}
                      >
                        {checkingRoomOrders ? 'Đang kiểm tra order…' : '+ Order dịch vụ'}
                      </button>
                      <button
                        type="button"
                        className="is-available"
                        disabled={selected.status !== 'occupied' || !detailReady}
                        onClick={() => setStayMode('extend')}
                      >
                        + Thêm giờ/combo
                      </button>
                      <button
                        type="button"
                        className="is-available"
                        disabled={selected.status !== 'occupied' || !detailReady || Boolean(meter)}
                        onClick={() => setStayMode('change')}
                      >
                        Đổi phòng
                      </button>
                      <button type="button" disabled>
                        Báo sự cố
                      </button>
                    </div>
                    <button
                      type="button"
                      className="room-checkout"
                      disabled={selected.status !== 'occupied' || !currentBooking?.id}
                      onClick={/* [Trả phòng] Đưa ID booking đang sử dụng phòng vào URL để CheckoutPage đọc. */ () => navigate(`/le-tan/bookings/${currentBooking.id}/checkout`)}
                    >
                      Checkout &amp; lập bill
                    </button>
                  </>
                )}
                {currentBooking && selected.status === 'reserved' && (
                  <>
                    <div className="room-detail-divider" />
                    <section className="room-reservation-facts" aria-label="Thông tin booking">
                      <div>
                        <span>Lịch đặt gần nhất</span>
                        <strong>
                          {scheduleDateLabel} · {timeText(currentBooking.plannedStart, timezone)}–
                          {timeText(currentBooking.plannedEnd, timezone)}
                        </strong>
                        <small>
                          {now < roomBookingStart
                            ? 'Sắp có khách · chưa nhận phòng'
                            : 'Đã đến giờ · chưa nhận phòng'}
                        </small>
                      </div>
                      <div className="room-detail-divider" />
                      <div>
                        <span>Thông tin booking</span>
                        <strong>
                          {currentBooking.contactName} · {currentBooking.code}
                        </strong>
                        <small>
                          {currentBooking.guestCount || 0}
                          {' khách · '}
                          {Number(
                            currentBooking.depositReceivedAmount ?? currentBooking.depositBalance
                          ) > 0
                            ? 'đã ghi nhận tiền cọc'
                            : 'chưa ghi nhận tiền cọc'}
                        </small>
                      </div>
                    </section>
                    <button
                      type="button"
                      className="room-reservation-link"
                      onClick={openRoomBookings}
                    >
                      <strong>Xem mọi booking của {selected.code}</strong>
                      <span>
                        Mở Booking ngày {dateInputText(date)} với bộ lọc phòng {selected.code} được
                        chọn sẵn.
                      </span>
                    </button>
                  </>
                )}
                {currentBooking && selected.status !== 'reserved' && (
                  <>
                    <div className="room-detail-divider" />
                    <dl className="room-detail-facts">
                      <div>
                        <dt>Combo đang dùng</dt>
                        <dd>{activeCombo || 'Theo giờ'}</dd>
                      </div>
                      <div>
                        <dt>Khách hàng</dt>
                        <dd>{currentBooking.contactName}</dd>
                      </div>
                      <div>
                        <dt>Nhận phòng</dt>
                        <dd>
                          {dateTimeText(
                            currentBooking.actualCheckin || currentBooking.plannedStart,
                            timezone
                          )}
                        </dd>
                      </div>
                      <div>
                        <dt>Giờ trả dự kiến</dt>
                        <dd>{dateTimeText(currentBooking.plannedEnd, timezone)}</dd>
                      </div>
                    </dl>
                    {selected.status === 'occupied' && (
                      <section className="room-usage">
                        <span>Thời gian sử dụng</span>
                        <strong>{elapsedText}</strong>
                        {usageStopped && (
                          <small className={selectedOverdue ? 'is-overdue' : 'is-ended'}>
                            Đã dừng tại giờ trả dự kiến
                          </small>
                        )}
                      </section>
                    )}
                    <div className="room-detail-total">
                      <span>Tạm tính cần thanh toán</span>
                      <strong>{checkoutAmountText}</strong>
                    </div>
                  </>
                )}
                {selectedPendingOrders.length > 0 && (
                  <section className="room-pending-orders" aria-label="Yêu cầu món đang chờ">
                    <div className="room-pending-orders-mark" aria-hidden="true">
                      <svg viewBox="0 0 24 24">
                        <path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4" />
                      </svg>
                    </div>
                    <div>
                      <strong>{selectedPendingOrders.length} order QR đang chờ</strong>
                      <span>{selectedPendingOrders.map((order) => order.code).join(' · ')}</span>
                    </div>
                    <button type="button" onClick={openSelectedRoomOrders}>
                      Xử lý tại đây
                    </button>
                  </section>
                )}
                {meter && (
                  <p className="room-meter-note">
                    {'Giờ lẻ: '}
                    {meter.status === 'RUNNING'
                      ? 'đang chạy'
                      : `đã chốt ${meter.billedMinutes} phút`}
                  </p>
                )}
              </>
            ) : (
              <p className="room-empty">Chọn một phòng để xem thông tin.</p>
            )}
          </div>
        </aside>
      </div>
      {walkInOpen && selected && (
        <WalkInDialog
          room={selected}
          options={options}
          onClose={() => {
            setWalkInOpen(false);
            setReload((value) => value + 1);
          }}
          onOpened={() => {
            setWalkInOpen(false);
            setNotice('Đã check-in thành công.');
            setReload((value) => value + 1);
          }}
        />
      )}
      <dialog
        ref={scheduleDialogRef}
        className="room-schedule-dialog"
        aria-labelledby="room-schedule-title"
        onClose={() => setScheduleOpen(false)}
      >
        <header>
          <div>
            <h2 id="room-schedule-title">Lịch phòng {selected?.code}</h2>
            <p>{dateInputText(date)} · các booking trong ngày</p>
          </div>
          <button type="button" aria-label="Đóng lịch phòng" onClick={() => setScheduleOpen(false)}>
            ×
          </button>
        </header>
        {selectedRoomBookings.length ? (
          <PaginatedList as="ol" pageSize={5} className="room-schedule-list">
            {selectedRoomBookings.map((booking) => (
              <li key={booking.id}>
                <div className="room-schedule-row">
                  <strong>
                    {timeText(booking.plannedStart, timezone)}–
                    {timeText(booking.plannedEnd, timezone)}
                  </strong>
                  <span
                    className={`room-schedule-status status-${String(booking.status || '')
                      .toLowerCase()
                      .replace('_', '-')}`}
                  >
                    {bookingStatusText(booking.status)}
                  </span>
                </div>
                <p>
                  {booking.contactName || 'Chưa có tên khách'} · {booking.code}
                </p>
                <button type="button" onClick={() => openSelectedBooking(booking)}>
                  Xem booking
                </button>
              </li>
            ))}
          </PaginatedList>
        ) : (
          <p className="room-schedule-empty">
            Chưa có booking nào của phòng này trong ngày {dateInputText(date)}.
          </p>
        )}
        <button
          type="button"
          className="room-schedule-close"
          onClick={() => setScheduleOpen(false)}
        >
          Đóng
        </button>
      </dialog>
      <dialog
        ref={orderDialogRef}
        className="room-order-dialog"
        aria-labelledby="room-order-title"
        onClose={() => setOrderDialogOpen(false)}
      >
        <header>
          <div>
            <h2 id="room-order-title">Order dịch vụ · {selected?.code}</h2>
            <p>{currentBooking?.contactName}</p>
          </div>
          <button
            type="button"
            aria-label="Đóng order dịch vụ"
            disabled={orderSubmitting}
            onClick={() => setOrderDialogOpen(false)}
          >
            ×
          </button>
        </header>
        <p className="room-order-guidance">
          Chọn món và số lượng. Order sẽ được ghi nhận vào booking, cập nhật phí và tồn kho ngay.
        </p>
        {orderError && (
          <div className="room-order-error" role="alert">
            {orderError}
          </div>
        )}
        {orderLoading ? (
          <p className="room-order-empty" role="status">
            Đang tải thực đơn…
          </p>
        ) : orderMenu.length === 0 ? (
          <p className="room-order-empty">Chưa có món khả dụng để order.</p>
        ) : (
          <form onSubmit={submitServiceOrder}>
            {/* BR-123: danh sách phân công chỉ gồm lễ tân đang làm ca tại cơ sở của booking. */}
            <ServingEmployeeSelect className="room-order-employee" employees={orderEmployees}
              value={orderEmployeeId} onChange={setOrderEmployeeId} disabled={orderSubmitting} error={orderEmployeeError} />
            <div className="room-order-filters">
              <label className="room-order-search">
                Tìm món
                <span>
                  <svg viewBox="0 0 24 24" aria-hidden="true">
                    <circle cx="10.5" cy="10.5" r="6.5" />
                    <path d="m16 16 4 4" />
                  </svg>
                  <input
                    type="search"
                    placeholder="Nhập tên món…"
                    value={orderSearch}
                    disabled={orderSubmitting}
                    aria-controls="room-order-items"
                    onChange={(event) => setOrderSearch(event.target.value)}
                    onKeyDown={(event) => {
                      if (event.key === 'Enter') event.preventDefault();
                    }}
                  />
                </span>
              </label>
              <label className="room-order-category">
                Danh mục
                <select
                  value={orderCategory}
                  disabled={orderSubmitting}
                  aria-controls="room-order-items"
                  onChange={(event) => setOrderCategory(event.target.value)}
                >
                  <option value="all">Tất cả</option>
                  <option value="Đồ ăn">Đồ ăn</option>
                  <option value="Đồ uống">Đồ uống</option>
                </select>
              </label>
            </div>
            <p className="room-order-result-count" role="status">
              Hiển thị {visibleOrderMenu.length}/{orderMenu.length}
              {' món · Đã chọn '}
              {orderLines.length} món
            </p>
            <PaginatedList as="div" pageSize={4} className="room-order-items" id="room-order-items">
              {visibleOrderMenu.length === 0 ? (
                <div className="room-order-no-results">
                  {/* MSG01: thông báo khi không có món khớp từ khóa và bộ lọc. */}
                  <p>Không tìm thấy kết quả phù hợp. Hãy thử thay đổi từ khóa hoặc bộ lọc.</p>
                  <button
                    type="button"
                    disabled={orderSubmitting}
                    onClick={() => {
                      setOrderSearch('');
                      setOrderCategory('all');
                    }}
                  >
                    Đặt lại bộ lọc
                  </button>
                </div>
              ) : (
                visibleOrderMenu.map((item) => {
                  const quantity = orderQuantities[item.id] || 0;
                  return (
                    <article className="room-order-item" key={item.id}>
                      <div>
                        <strong>{item.name}</strong>
                        <span>{formatVnd(item.salePrice)}</span>
                      </div>
                      <div className="room-order-quantity">
                        <button
                          type="button"
                          aria-label={`Giảm ${item.name}`}
                          disabled={quantity === 0 || orderSubmitting}
                          onClick={() => changeOrderQuantity(item.id, quantity - 1)}
                        >
                          −
                        </button>
                        <span>{quantity}</span>
                        <button
                          type="button"
                          aria-label={`Tăng ${item.name}`}
                          disabled={orderSubmitting}
                          onClick={() => changeOrderQuantity(item.id, quantity + 1)}
                        >
                          +
                        </button>
                      </div>
                    </article>
                  );
                })
              )}
            </PaginatedList>
            <footer className="room-order-footer">
              <span>
                Tạm tính <strong>{formatVnd(orderTotal)}</strong>
              </span>
              <button
                type="submit"
                disabled={
                  orderLoading || orderSubmitting || !canAssignEmployee(orderEmployees, orderEmployeeId) || orderLines.length === 0
                }
              >
                {orderSubmitting ? 'Đang ghi nhận…' : 'Ghi nhận order'}
              </button>
            </footer>
          </form>
        )}
        <button
          type="button"
          className="room-order-close"
          disabled={orderSubmitting}
          onClick={() => setOrderDialogOpen(false)}
        >
          Đóng
        </button>
      </dialog>
      {stayMode && currentBooking && (
        <BookingStayDialog
          key={`${currentBooking.id}-${stayMode}`}
          booking={currentBooking}
          detail={detail}
          initialMode={stayMode}
          onClose={() => setStayMode(null)}
          onSave={saveStay}
          busy={busy}
          timezone={timezone}
        />
      )}
      {!orderDialogOpen && !scheduleOpen && (
        <IncomingRoomOrderDialog
          orders={incomingOrders}
          employees={orderEmployees}
          employeeError={orderEmployeeError}
          busy={busy}
          error={incomingOrderError}
          notice={incomingOrderNotice}
          onConfirm={confirmIncomingOrder}
          onReject={rejectIncomingOrder}
          onDefer={deferIncomingOrder}
        />
      )}
    </AppShell>
  );
}
