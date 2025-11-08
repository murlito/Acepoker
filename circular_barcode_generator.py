#!/usr/bin/env python3
"""
Генератор уникальных круглых штрих-кодов для игральных карт
Формат: радиальные сектора с черно-белыми паттернами
Только вы сможете их прочитать!
"""

import numpy as np
from PIL import Image, ImageDraw
import os

# Список всех 52 карт
RANKS = ['A', '2', '3', '4', '5', '6', '7', '8', '9', '10', 'J', 'Q', 'K']
SUITS = ['S', 'H', 'D', 'C']  # Spades, Hearts, Diamonds, Clubs

# Секретный ключ для шифрования (только вы знаете!)
SECRET_KEY = 0b101101  # 6-bit key (можете изменить на любое число 0-63)

# Параметры кода
CODE_SIZE = 200  # Размер изображения в пикселях
CENTER_RADIUS = 20  # Радиус центрального маркера
NUM_RINGS = 6  # Количество колец с данными
NUM_SECTORS = 8  # Количество секторов на кольцо


def card_to_id(rank, suit):
    """
    Преобразует карту в уникальный ID (0-51)
    """
    rank_idx = RANKS.index(rank)
    suit_idx = SUITS.index(suit)
    return suit_idx * 13 + rank_idx


def encode_data(card_id, secret_key=SECRET_KEY):
    """
    Кодирует ID карты с шифрованием XOR и контрольной суммой
    
    Возвращает массив битов для кодирования в кольца
    """
    # Шифруем ID (6 бит)
    encrypted_id = card_id ^ secret_key
    
    # Вычисляем контрольную сумму (простая: сумма битов % 8)
    checksum = bin(encrypted_id).count('1') % 8
    
    # Формируем битовый массив:
    # - 3 бита маркера начала (111)
    # - 6 бит зашифрованного ID
    # - 3 бита контрольной суммы
    bits = []
    
    # Маркер начала
    bits.extend([1, 1, 1])
    
    # Зашифрованный ID (6 бит)
    for i in range(6):
        bits.append((encrypted_id >> (5 - i)) & 1)
    
    # Контрольная сумма (3 бита)
    for i in range(3):
        bits.append((checksum >> (2 - i)) & 1)
    
    # Дополняем до NUM_RINGS * NUM_SECTORS битов
    total_bits_needed = NUM_RINGS * NUM_SECTORS
    while len(bits) < total_bits_needed:
        bits.append(0)  # Padding
    
    return bits[:total_bits_needed]


def generate_circular_barcode(rank, suit, secret_key=SECRET_KEY):
    """
    Генерирует круглый штрих-код для карты
    """
    card_id = card_to_id(rank, suit)
    bits = encode_data(card_id, secret_key)
    
    # Создаём изображение
    img = Image.new('RGB', (CODE_SIZE, CODE_SIZE), 'white')
    draw = ImageDraw.Draw(img)
    
    center_x = CODE_SIZE // 2
    center_y = CODE_SIZE // 2
    
    # Рисуем центральный маркер (чёрный круг)
    draw.ellipse(
        [center_x - CENTER_RADIUS, center_y - CENTER_RADIUS,
         center_x + CENTER_RADIUS, center_y + CENTER_RADIUS],
        fill='black'
    )
    
    # Рисуем кольца с секторами (БЫСТРЫЙ МЕТОД - NumPy polar)
    ring_width = (CODE_SIZE // 2 - CENTER_RADIUS) / NUM_RINGS
    
    # Создаём сетку координат для всего изображения
    y_coords, x_coords = np.ogrid[:CODE_SIZE, :CODE_SIZE]
    
    # Вычисляем расстояние и угол для каждого пикселя
    dx = x_coords - center_x
    dy = y_coords - center_y
    distance = np.sqrt(dx**2 + dy**2)
    angle = np.arctan2(dy, dx)
    angle[angle < 0] += 2 * np.pi
    
    # Конвертируем изображение в NumPy массив для быстрой работы
    img_array = np.array(img)
    
    # ВАЖНО: Читаем биты ПО СЕКТОРАМ (не по кольцам!)
    # Это позволяет декодеру правильно работать с ротацией
    bit_index = 0
    for sector in range(NUM_SECTORS):
        # Углы сектора (в радианах)
        start_angle_rad = sector * (2 * np.pi / NUM_SECTORS)
        end_angle_rad = (sector + 1) * (2 * np.pi / NUM_SECTORS)
        
        for ring in range(NUM_RINGS):
            inner_radius = CENTER_RADIUS + ring * ring_width
            outer_radius = inner_radius + ring_width
            
            # Получаем бит для этого кольца этого сектора
            bit_value = bits[bit_index]
            bit_index += 1
            
            # Цвет: чёрный для 1, белый для 0
            color = 0 if bit_value == 1 else 255
            
            # Маска для этого кольцевого сектора (векторная операция!)
            mask = ((distance >= inner_radius) & 
                    (distance <= outer_radius) & 
                    (angle >= start_angle_rad) & 
                    (angle < end_angle_rad))
            
            # Применяем цвет ко всем пикселям в маске
            img_array[mask] = color
    
    # Конвертируем обратно в PIL изображение
    img = Image.fromarray(img_array)
    
    # Перерисовываем центральный маркер поверх всего
    draw.ellipse(
        [center_x - CENTER_RADIUS, center_y - CENTER_RADIUS,
         center_x + CENTER_RADIUS, center_y + CENTER_RADIUS],
        fill='black'
    )
    
    return img


def generate_all_barcodes(output_dir='circular_barcodes'):
    """
    Генерирует штрих-коды для всех 52 карт
    """
    # Создаём директорию
    os.makedirs(output_dir, exist_ok=True)
    
    print(f"🎴 Генерация круглых штрих-кодов для 52 карт...")
    print(f"🔐 Секретный ключ: {SECRET_KEY} (0b{SECRET_KEY:06b})")
    print()
    
    for suit in SUITS:
        for rank in RANKS:
            card_name = f"{rank}{suit}"
            card_id = card_to_id(rank, suit)
            
            # Генерируем код
            img = generate_circular_barcode(rank, suit)
            
            # Сохраняем
            filename = f"{output_dir}/{card_name}.png"
            img.save(filename)
            
            print(f"✅ {card_name:4s} (ID: {card_id:2d}) → {filename}")
    
    print()
    print(f"🎉 Готово! Сгенерировано 52 уникальных штрих-кода!")
    print(f"📁 Папка: {output_dir}/")
    print()
    print("🔍 Как использовать:")
    print("1. Распечатайте коды и наклейте их по центру карт")
    print("2. Android приложение будет распознавать их автоматически")
    print(f"3. Только те, кто знает ключ {SECRET_KEY}, смогут их прочитать!")


if __name__ == '__main__':
    generate_all_barcodes()
    
    # Создаём также файл с ключом для Android
    with open('SECRET_KEY.txt', 'w') as f:
        f.write(f"SECRET_KEY = {SECRET_KEY}\n")
        f.write(f"BINARY = 0b{SECRET_KEY:06b}\n")
        f.write(f"\n")
        f.write(f"Используйте этот ключ в Android приложении для декодирования!\n")
    
    print("📝 Секретный ключ сохранён в SECRET_KEY.txt")
