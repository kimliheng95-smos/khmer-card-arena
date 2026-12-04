import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { apiBaseUrl } from '../utils/api-url';
import { ChatMessage, GameType } from './game';

export interface Room {
  roomId: number;
  roomCode: string;
  roomType: string;
  gameType: GameType;
  status: string;
  maxPlayers: number;
  currentPlayers: number;
  hostName: string;
}

export interface RoomPlayer {
  userId: number;
  username: string;
  displayName: string;
  isHost: boolean;
  joinedAt: string;
}

@Injectable({
  providedIn: 'root',
})
export class RoomService {
  private apiUrl = `${apiBaseUrl()}/rooms`;

  constructor(private http: HttpClient) {}

  // Create Private or Public Room (2..6 players, or 2..4 for Tien Len)
  createRoom(
    roomType: string,
    maxPlayers = 6,
    gameType: GameType = 'BACCARAT',
  ): Observable<Room> {
    return this.http.post<Room>(`${this.apiUrl}/create`, { roomType, maxPlayers, gameType });
  }

  // Join Private Room
  joinPrivateRoom(roomCode: string): Observable<Room> {
    return this.http.post<Room>(`${this.apiUrl}/join/private`, { roomCode });
  }

  // Join Public Room
  joinPublicRoom(roomId: number): Observable<Room> {
    return this.http.post<Room>(`${this.apiUrl}/join/public/${roomId}`, {});
  }

  // Get Public Rooms
  getPublicRooms(): Observable<Room[]> {
    return this.http.get<Room[]>(`${this.apiUrl}/public`);
  }

  // Get Active Rooms for Current User
  getMyRooms(): Observable<Room[]> {
    return this.http.get<Room[]>(`${this.apiUrl}/my`);
  }

  // Get Room Detail by ID
  getRoom(roomId: number): Observable<Room> {
    return this.http.get<Room>(`${this.apiUrl}/${roomId}`);
  }

  // Get Room Players
  getRoomPlayers(roomId: number): Observable<RoomPlayer[]> {
    return this.http.get<RoomPlayer[]>(`${this.apiUrl}/${roomId}/players`);
  }

  // Leave Room
  leaveRoom(roomId: number): Observable<string> {
    return this.http.post(`${this.apiUrl}/${roomId}/leave`, {}, { responseType: 'text' });
  }

  // Send live chat message to everyone in the room
  sendChat(roomId: number, text: string): Observable<ChatMessage> {
    return this.http.post<ChatMessage>(`${this.apiUrl}/${roomId}/chat`, { text });
  }
}
