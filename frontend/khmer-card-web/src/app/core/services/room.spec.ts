import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { RoomService } from './room';

describe('RoomService', () => {
  let service: RoomService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(RoomService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('creates and joins rooms via backend API', () => {
    service.createRoom('PRIVATE', 4, 'TIEN_LEN').subscribe();
    const createReq = http.expectOne('http://localhost:8080/api/rooms/create');
    expect(createReq.request.method).toBe('POST');
    expect(createReq.request.body).toEqual({
      roomType: 'PRIVATE',
      maxPlayers: 4,
      gameType: 'TIEN_LEN',
    });
    createReq.flush({});

    service.joinPrivateRoom('ABC123').subscribe();
    const joinPriv = http.expectOne('http://localhost:8080/api/rooms/join/private');
    expect(joinPriv.request.body).toEqual({ roomCode: 'ABC123' });
    joinPriv.flush({});

    service.getMyRooms().subscribe();
    const myRooms = http.expectOne('http://localhost:8080/api/rooms/my');
    expect(myRooms.request.method).toBe('GET');
    myRooms.flush([]);
  });
});
